package com.skillbridge.chat;

import com.skillbridge.common.ApiException;
import com.skillbridge.session.ExchangeSession;
import com.skillbridge.session.SessionRepository;
import com.skillbridge.user.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {
    static final int MAX_LENGTH = 1000;
    private static final int MAX_HISTORY = 100;

    private final ChatMessageRepository messages;
    private final SessionRepository sessions;
    private final UserRepository users;
    private final ChatRateLimiter rateLimiter;

    public ChatService(ChatMessageRepository messages, SessionRepository sessions, UserRepository users,
                       ChatRateLimiter rateLimiter) {
        this.messages = messages;
        this.sessions = sessions;
        this.users = users;
        this.rateLimiter = rateLimiter;
    }

    /** Validates, authorizes and stores one message. The caller broadcasts it once this has committed. */
    @Transactional
    public ChatMessageView post(long me, long sessionId, String rawBody) {
        String body = rawBody == null ? "" : rawBody.strip();
        if (body.isEmpty()) {
            throw ApiException.badRequest("EMPTY_MESSAGE", "Message cannot be empty.");
        }
        if (body.length() > MAX_LENGTH) {
            throw ApiException.badRequest("MESSAGE_TOO_LONG", "Messages can be at most " + MAX_LENGTH + " characters.");
        }
        if (!rateLimiter.tryAcquire(me)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "You are sending messages too quickly. Wait a moment.");
        }
        ExchangeSession session = requireRoom(me, sessionId);
        // Microseconds is what the database stores, so live and reloaded messages compare equal.
        return ChatMessageView.of(messages.save(new ChatMessage(session, users.getReferenceById(me), body,
                Instant.now().truncatedTo(ChronoUnit.MICROS))));
    }

    /** One page of history, oldest first. {@code before} is the id of the oldest message already loaded. */
    @Transactional(readOnly = true)
    public List<ChatMessageView> history(long me, long sessionId, Long before, int limit) {
        requireRoom(me, sessionId);
        Limit max = Limit.of(Math.min(Math.max(limit, 1), MAX_HISTORY));
        List<ChatMessage> newestFirst = new ArrayList<>(before == null
                ? messages.findLatest(sessionId, max)
                : messages.findBefore(sessionId, before, max));
        Collections.reverse(newestFirst);
        return newestFirst.stream().map(ChatMessageView::of).toList();
    }

    @Transactional(readOnly = true)
    public void requireAccess(long me, long sessionId) {
        requireRoom(me, sessionId);
    }

    private ExchangeSession requireRoom(long me, long sessionId) {
        ExchangeSession session = sessions.findById(sessionId)
                .orElseThrow(() -> ApiException.notFound("Session not found."));
        session.requireParticipant(me);
        if (!session.getStatus().chatOpen()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CHAT_LOCKED", "Chat opens once the session is confirmed.");
        }
        return session;
    }
}
