package com.skillbridge.review;

import com.skillbridge.common.ApiException;
import com.skillbridge.session.ExchangeSession;
import com.skillbridge.session.SessionService;
import com.skillbridge.session.SessionStatus;
import com.skillbridge.user.User;
import com.skillbridge.user.UserRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final ReviewRepository reviews;
    private final SessionService sessions;
    private final UserRepository users;

    public ReviewService(ReviewRepository reviews, SessionService sessions, UserRepository users) {
        this.reviews = reviews;
        this.sessions = sessions;
        this.users = users;
    }

    public record ReviewView(long id, String reviewerName, int rating, String comment, Instant createdAt) {
        static ReviewView of(Review r) {
            return new ReviewView(r.getId(), r.getReviewer().getDisplayName(), r.getRating(),
                    r.getComment(), r.getCreatedAt());
        }
    }

    /**
     * The participant and session locks make the "already reviewed" check race-free; the unique index
     * on (session_id, reviewer_id) backs it up.
     */
    @Transactional
    public ReviewView submit(long me, long sessionId, int rating, String comment) {
        ExchangeSession session = sessions.lockForParticipant(me, sessionId);
        if (session.getStatus() != SessionStatus.COMPLETED) {
            throw ApiException.conflict("SESSION_NOT_COMPLETED", "You can rate a session only after it is completed.");
        }
        if (reviews.existsBySessionIdAndReviewerId(sessionId, me)) {
            throw ApiException.conflict("ALREADY_REVIEWED", "You have already rated this session.");
        }
        User peer = session.peerOf(me);
        Review review = reviews.saveAndFlush(new Review(session, users.getReferenceById(me), peer, rating,
                comment == null ? "" : comment.strip()));
        users.addRating(peer.getId(), rating);
        return ReviewView.of(review);
    }

    @Transactional(readOnly = true)
    public List<ReviewView> about(long userId) {
        return reviews.findTop20ByRevieweeIdOrderByCreatedAtDescIdDesc(userId).stream().map(ReviewView::of).toList();
    }
}
