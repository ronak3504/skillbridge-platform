package com.skillbridge.chat;

import java.time.Instant;

public record ChatMessageView(long id, long sessionId, long senderId, String senderName, String body, Instant sentAt) {
    static ChatMessageView of(ChatMessage m) {
        return new ChatMessageView(m.getId(), m.getSession().getId(), m.getSender().getId(),
                m.getSender().getDisplayName(), m.getBody(), m.getSentAt());
    }
}
