package com.skillbridge.session;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SessionRepository extends JpaRepository<ExchangeSession, Long> {

    record Participants(Long requesterId, Long partnerId) {}

    record StatusCount(SessionStatus status, Long total) {}

    /** A projection, so nothing stale enters the persistence context before the locks are held. */
    @Query("select new com.skillbridge.session.SessionRepository$Participants(s.requester.id, s.partner.id) "
            + "from ExchangeSession s where s.id = :id")
    Optional<Participants> findParticipants(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ExchangeSession s where s.id = :id")
    Optional<ExchangeSession> findForUpdate(long id);

    /** Half-open ranges: back-to-back sessions do not overlap. */
    @Query("""
            select new com.skillbridge.session.SessionRepository$Participants(s.requester.id, s.partner.id)
              from ExchangeSession s
             where s.status in :statuses
               and s.startAt < :endAt and s.endAt > :startAt
               and (s.requester.id in :userIds or s.partner.id in :userIds)
               and s.id <> :excludedId
            """)
    List<Participants> findOverlaps(Collection<Long> userIds, Collection<SessionStatus> statuses,
                                    Instant startAt, Instant endAt, long excludedId);

    @EntityGraph(attributePaths = {"requester", "partner", "requesterTeaches", "partnerTeaches"})
    @Query("select s from ExchangeSession s where (s.requester.id = :me or s.partner.id = :me) and s.status in :statuses")
    Page<ExchangeSession> findMine(long me, Collection<SessionStatus> statuses, Pageable pageable);

    @Query("select new com.skillbridge.session.SessionRepository$StatusCount(s.status, count(s)) "
            + "from ExchangeSession s where s.requester.id = :me or s.partner.id = :me group by s.status")
    List<StatusCount> countMine(long me);
}
