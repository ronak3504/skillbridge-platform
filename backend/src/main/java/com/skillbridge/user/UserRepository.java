package com.skillbridge.user;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    /** {@code SELECT ... FOR UPDATE}: the per-user mutex behind booking and rating. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findForUpdate(long id);

    @Modifying
    @Query(value = "UPDATE users SET rating_sum = rating_sum + :rating, rating_count = rating_count + 1 "
            + "WHERE id = :id", nativeQuery = true)
    void addRating(long id, int rating);
}
