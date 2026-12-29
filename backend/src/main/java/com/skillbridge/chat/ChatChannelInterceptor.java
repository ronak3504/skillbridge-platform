package com.skillbridge.chat;

import com.skillbridge.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

/**
 * Authorizes every inbound STOMP frame against an allow-list. Anything not listed is refused, which
 * covers wildcard subscriptions ({@code /topic/**}) and publishing straight to a broker topic.
 *
 * <p>A refused frame is dropped and answered with a STOMP ERROR, which also closes the connection. The
 * ERROR is sent from here because Spring's ordered inbound channel (setPreserveReceiveOrder) logs and
 * swallows exceptions thrown by interceptors, which would leave the client waiting for a reply.
 */
@Component
public class ChatChannelInterceptor implements ChannelInterceptor {
    private static final Pattern ROOM_TOPIC = Pattern.compile("/topic/sessions/(\\d{1,18})/chat");
    private static final Pattern ROOM_SEND = Pattern.compile("/app/sessions/\\d{1,18}/chat");
    private static final String ERRORS = "/user/queue/errors";

    private static final Logger log = LoggerFactory.getLogger(ChatChannelInterceptor.class);

    private final ChatService chat;
    private final MessageChannel outbound;

    /** The outbound channel is lazy because it is built from the configuration that uses this class. */
    public ChatChannelInterceptor(ChatService chat, @Lazy @Qualifier("clientOutboundChannel") MessageChannel outbound) {
        this.chat = chat;
        this.outbound = outbound;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor frame = StompHeaderAccessor.wrap(message);
        StompCommand command = frame.getCommand();
        if (command == null || command == StompCommand.DISCONNECT || command == StompCommand.UNSUBSCRIBE) {
            return message;
        }
        try {
            authorize(frame, command);
            return message;
        } catch (ApiException e) {
            refuse(frame.getSessionId(), e.code(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Could not authorize a {} frame", command, e);
            refuse(frame.getSessionId(), "INTERNAL", "The request could not be processed.");
        }
        return null;
    }

    private void authorize(StompHeaderAccessor frame, StompCommand command) {
        Principal user = frame.getUser();
        if (user == null || expired(frame.getSessionAttributes())) {
            throw ApiException.unauthorized("Your session has expired. Sign in again.");
        }
        String destination = frame.getDestination() == null ? "" : frame.getDestination();
        if (command == StompCommand.SUBSCRIBE) {
            Matcher room = ROOM_TOPIC.matcher(destination);
            if (room.matches()) {
                chat.requireAccess(Long.parseLong(user.getName()), Long.parseLong(room.group(1)));
            } else if (!destination.equals(ERRORS)) {
                throw ApiException.forbidden("You cannot subscribe to this destination.");
            }
        } else if (command == StompCommand.SEND && !ROOM_SEND.matcher(destination).matches()) {
            // Room membership for allowed sends is checked in ChatService.post.
            throw ApiException.forbidden("You cannot send to this destination.");
        }
    }

    private void refuse(String connectionId, String code, String detail) {
        StompHeaderAccessor error = StompHeaderAccessor.create(StompCommand.ERROR);
        error.setSessionId(connectionId);
        error.setMessage(code);
        error.setContentType(MimeTypeUtils.TEXT_PLAIN);
        outbound.send(MessageBuilder.createMessage(
                detail.getBytes(StandardCharsets.UTF_8), error.getMessageHeaders()));
    }

    private static boolean expired(Map<String, Object> attributes) {
        return attributes == null
                || !(attributes.get(JwtHandshakeInterceptor.EXPIRES_AT) instanceof Instant expiresAt)
                || !Instant.now().isBefore(expiresAt);
    }
}
