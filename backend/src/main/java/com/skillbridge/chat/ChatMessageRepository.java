package com.skillbridge.chat;

import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    @Query("select m from ChatMessage m join fetch m.sender where m.session.id = :sessionId "
            + "order by m.sentAt desc, m.id desc")
    List<ChatMessage> findLatest(long sessionId, Limit limit);

    /** Messages strictly before the cursor message, in the same (sentAt, id) order as findLatest. */
    @Query("select m from ChatMessage m join fetch m.sender, ChatMessage c "
            + "where c.id = :before and c.session.id = :sessionId and m.session.id = :sessionId "
            + "and (m.sentAt < c.sentAt or (m.sentAt = c.sentAt and m.id < c.id)) "
            + "order by m.sentAt desc, m.id desc")
    List<ChatMessage> findBefore(long sessionId, long before, Limit limit);
}
