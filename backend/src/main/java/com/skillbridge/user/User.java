package com.skillbridge.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String displayName;

    @Column(nullable = false)
    private String bio;

    @Column(nullable = false)
    private String timezone;

    // Changed only by UserRepository.addRating, which increments in SQL. Marking the columns
    // non-updatable stops a concurrent profile save from writing stale totals back.
    @Column(nullable = false, updatable = false)
    private int ratingSum;

    @Column(nullable = false, updatable = false)
    private int ratingCount;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected User() {}

    public User(String email, String passwordHash, String displayName, String bio, String timezone) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.bio = bio;
        this.timezone = timezone;
        this.createdAt = Instant.now();
    }

    public void updateProfile(String displayName, String bio, String timezone) {
        this.displayName = displayName;
        this.bio = bio;
        this.timezone = timezone;
    }

    /** Average rating rounded to two decimals, or null when nobody has rated this user yet. */
    public Double getAverageRating() {
        return average(ratingSum, ratingCount);
    }

    public static Double average(int sum, int count) {
        return count == 0 ? null : Math.round(100.0 * sum / count) / 100.0;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getBio() {
        return bio;
    }

    public String getTimezone() {
        return timezone;
    }

    public int getRatingCount() {
        return ratingCount;
    }
}
