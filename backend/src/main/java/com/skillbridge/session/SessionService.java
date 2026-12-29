package com.skillbridge.session;

import com.skillbridge.common.ApiException;
import com.skillbridge.common.PageResponse;
import com.skillbridge.review.Review;
import com.skillbridge.review.ReviewRepository;
import com.skillbridge.session.SessionController.BookingRequest;
import com.skillbridge.session.SessionRepository.Participants;
import com.skillbridge.session.SessionRepository.StatusCount;
import com.skillbridge.skill.Skill;
import com.skillbridge.skill.SkillKind;
import com.skillbridge.skill.SkillRepository;
import com.skillbridge.skill.UserSkillRepository;
import com.skillbridge.user.User;
import com.skillbridge.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Books sessions and moves them through their lifecycle.
 *
 * <p>Every write first locks both participants' user rows, always in ascending id order. Bookings that
 * share a participant therefore run one after another, so the overlap check and the insert that follows
 * it are atomic, and the fixed order prevents two bookings from deadlocking each other.
 */
@Service
public class SessionService {
    private static final Duration MAX_LEAD = Duration.ofDays(180);

    private final SessionRepository sessions;
    private final UserRepository users;
    private final SkillRepository skills;
    private final UserSkillRepository userSkills;
    private final ReviewRepository reviews;

    public SessionService(SessionRepository sessions, UserRepository users, SkillRepository skills,
                          UserSkillRepository userSkills, ReviewRepository reviews) {
        this.sessions = sessions;
        this.users = users;
        this.skills = skills;
        this.userSkills = userSkills;
        this.reviews = reviews;
    }

    @Transactional
    public SessionView book(long me, BookingRequest request) {
        long partnerId = request.partnerId();
        if (partnerId == me) {
            throw ApiException.badRequest("SELF_BOOKING", "You cannot book a session with yourself.");
        }
        if (request.teachSkillId() == null && request.learnSkillId() == null) {
            throw ApiException.badRequest("NO_SKILL", "Choose at least one skill to exchange.");
        }
        Instant start = request.startAt().truncatedTo(ChronoUnit.MINUTES);
        Instant end = start.plus(Duration.ofMinutes(request.durationMinutes()));
        Instant now = Instant.now();
        if (!start.isAfter(now) || start.isAfter(now.plus(MAX_LEAD))) {
            throw ApiException.badRequest("INVALID_START", "Start time must be in the future and within 180 days.");
        }

        Map<Long, User> locked = lockUsers(me, partnerId);
        Skill iTeach = requireTaught(me, request.teachSkillId(), "You do not teach that skill.");
        Skill theyTeach = requireTaught(partnerId, request.learnSkillId(), "This peer does not teach that skill.");
        requireFree(me, partnerId, start, end, 0);

        String note = request.note() == null ? "" : request.note().strip();
        ExchangeSession session = sessions.save(new ExchangeSession(locked.get(me), locked.get(partnerId),
                iTeach, theyTeach, start, end, SessionStatus.PENDING, note));
        return SessionView.of(session, me, null);
    }

    @Transactional
    public SessionView accept(long me, long id) {
        return transition(me, id, session -> {
            session.accept(me, Instant.now());
            // The pending request already holds the slot; this re-check keeps the invariant even if
            // rows were created some other way.
            requireFree(me, session.peerOf(me).getId(), session.getStartAt(), session.getEndAt(), id);
        });
    }

    @Transactional
    public SessionView decline(long me, long id) {
        return transition(me, id, session -> session.decline(me));
    }

    @Transactional
    public SessionView cancel(long me, long id) {
        return transition(me, id, session -> session.cancel(me));
    }

    @Transactional
    public SessionView complete(long me, long id) {
        return transition(me, id, session -> session.complete(me, Instant.now()));
    }

    @Transactional(readOnly = true)
    public SessionView get(long me, long id) {
        ExchangeSession session = sessions.findById(id).orElseThrow(SessionService::missing);
        session.requireParticipant(me);
        return SessionView.of(session, me, ratings(me, List.of(session)).get(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<SessionView> list(long me, Set<SessionStatus> statuses, int page, int size) {
        Set<SessionStatus> wanted = statuses == null || statuses.isEmpty()
                ? Set.of(SessionStatus.values()) : statuses;
        // Upcoming work reads soonest-first, history newest-first.
        Sort byStart = Sort.by("startAt").and(Sort.by("id"));
        Sort sort = SessionStatus.HOLDS_SLOT.containsAll(wanted) ? byStart : byStart.descending();
        Page<ExchangeSession> found = sessions.findMine(me, wanted, PageRequest.of(page, size, sort));
        Map<Long, Integer> ratings = ratings(me, found.getContent());
        return PageResponse.of(
                found.getContent().stream().map(s -> SessionView.of(s, me, ratings.get(s.getId()))).toList(),
                page, size, found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Map<SessionStatus, Long> counts(long me) {
        Map<SessionStatus, Long> counts = new EnumMap<>(SessionStatus.class);
        for (SessionStatus status : SessionStatus.values()) {
            counts.put(status, 0L);
        }
        for (StatusCount row : sessions.countMine(me)) {
            counts.put(row.status(), row.total());
        }
        return counts;
    }

    /**
     * Locks both participants and then the session, in the order every writer uses, and returns the
     * freshly read session. Must be called inside a transaction.
     */
    public ExchangeSession lockForParticipant(long me, long id) {
        Participants p = sessions.findParticipants(id).orElseThrow(SessionService::missing);
        if (p.requesterId() != me && p.partnerId() != me) {
            throw ApiException.forbidden("You are not a participant in this session.");
        }
        lockUsers(p.requesterId(), p.partnerId());
        return sessions.findForUpdate(id).orElseThrow(SessionService::missing);
    }

    private SessionView transition(long me, long id, Consumer<ExchangeSession> change) {
        ExchangeSession session = lockForParticipant(me, id);
        change.accept(session);
        return SessionView.of(session, me, null);
    }

    private Map<Long, User> lockUsers(long a, long b) {
        Map<Long, User> locked = new HashMap<>();
        for (long id : new long[] {Math.min(a, b), Math.max(a, b)}) {
            locked.put(id, users.findForUpdate(id).orElseThrow(() -> ApiException.notFound("User not found.")));
        }
        return locked;
    }

    private Skill requireTaught(long teacherId, Long skillId, String message) {
        if (skillId == null) {
            return null;
        }
        if (!userSkills.existsByUserIdAndSkillIdAndKind(teacherId, skillId, SkillKind.TEACH)) {
            throw ApiException.badRequest("SKILL_NOT_TAUGHT", message);
        }
        return skills.getReferenceById(skillId);
    }

    private void requireFree(long me, long peerId, Instant start, Instant end, long excludedId) {
        List<Participants> clashes = sessions.findOverlaps(
                List.of(me, peerId), SessionStatus.HOLDS_SLOT, start, end, excludedId);
        if (!clashes.isEmpty()) {
            boolean mine = clashes.stream().anyMatch(p -> p.requesterId() == me || p.partnerId() == me);
            throw ApiException.conflict("SLOT_TAKEN", mine
                    ? "You already have a session that overlaps this time."
                    : "This peer already has a session that overlaps this time.");
        }
    }

    private Map<Long, Integer> ratings(long me, List<ExchangeSession> list) {
        Map<Long, Integer> ratings = new HashMap<>();
        if (!list.isEmpty()) {
            for (Review r : reviews.findByReviewerIdAndSessionIdIn(me, list.stream().map(ExchangeSession::getId).toList())) {
                ratings.put(r.getSession().getId(), r.getRating());
            }
        }
        return ratings;
    }

    private static ApiException missing() {
        return ApiException.notFound("Session not found.");
    }
}
