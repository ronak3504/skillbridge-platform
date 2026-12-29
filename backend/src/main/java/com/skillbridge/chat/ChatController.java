package com.skillbridge.chat;

import com.skillbridge.auth.CurrentUserId;
import com.skillbridge.common.ApiException;
import java.security.Principal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ChatController {
    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final ChatService chat;
    private final SimpMessagingTemplate broker;

    public ChatController(ChatService chat, SimpMessagingTemplate broker) {
        this.chat = chat;
        this.broker = broker;
    }

    public record SendMessage(String body) {}

    public record ChatError(String code, String message) {}

    @GetMapping("/api/sessions/{sessionId}/messages")
    List<ChatMessageView> history(@CurrentUserId Long me, @PathVariable long sessionId,
                                  @RequestParam(required = false) Long before,
                                  @RequestParam(defaultValue = "50") int limit) {
        return chat.history(me, sessionId, before, limit);
    }

    @MessageMapping("/sessions/{sessionId}/chat")
    void send(@DestinationVariable long sessionId, @Payload SendMessage message, Principal sender) {
        ChatMessageView saved = chat.post(Long.parseLong(sender.getName()), sessionId, message.body());
        // post() has committed by now, so subscribers never see a message that later rolls back.
        broker.convertAndSend("/topic/sessions/" + sessionId + "/chat", saved);
    }

    /** Rejected sends go only to the connection that made them, which stays open. */
    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    ChatError onError(Exception ex) {
        if (ex instanceof ApiException api) {
            return new ChatError(api.code(), api.getMessage());
        }
        if (ex instanceof MessageConversionException) {
            return new ChatError("BAD_MESSAGE", "Malformed message.");
        }
        log.error("Chat message failed", ex);
        return new ChatError("INTERNAL", "Your message could not be sent.");
    }
}
