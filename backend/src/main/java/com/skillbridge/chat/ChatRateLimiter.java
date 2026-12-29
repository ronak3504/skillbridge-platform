package com.skillbridge.chat;

import com.skillbridge.config.AppProperties;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** In-memory token bucket per user, shared by all of that user's connections to this instance. */
@Component
public class ChatRateLimiter {
    private static final int PURGE_THRESHOLD = 10_000;

    private record Bucket(double tokens, long updatedAt, boolean granted) {}

    private final ConcurrentHashMap<Long, Bucket> buckets = new ConcurrentHashMap<>();
    private final int burst;
    private final double refillPerNano;

    public ChatRateLimiter(AppProperties props) {
        this.burst = props.chat().rateLimit().burst();
        this.refillPerNano = props.chat().rateLimit().refillPerSecond() / 1_000_000_000.0;
    }

    public boolean tryAcquire(long userId) {
        long now = System.nanoTime();
        if (buckets.size() > PURGE_THRESHOLD) {
            // A bucket that would be full again carries no information.
            buckets.values().removeIf(b -> refilled(b, now) >= burst);
        }
        return buckets.compute(userId, (id, bucket) -> {
            double tokens = bucket == null ? burst : refilled(bucket, now);
            return tokens >= 1 ? new Bucket(tokens - 1, now, true) : new Bucket(tokens, now, false);
        }).granted();
    }

    private double refilled(Bucket bucket, long now) {
        return Math.min(burst, bucket.tokens() + Math.max(0, now - bucket.updatedAt()) * refillPerNano);
    }
}
