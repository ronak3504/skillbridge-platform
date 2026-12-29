package com.skillbridge.review;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    boolean existsBySessionIdAndReviewerId(long sessionId, long reviewerId);

    List<Review> findByReviewerIdAndSessionIdIn(long reviewerId, Collection<Long> sessionIds);

    @EntityGraph(attributePaths = "reviewer")
    List<Review> findTop20ByRevieweeIdOrderByCreatedAtDescIdDesc(long revieweeId);
}
