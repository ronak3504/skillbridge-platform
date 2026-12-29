package com.skillbridge.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(Jwt jwt, List<String> allowedOrigins, Chat chat, Seed seed) {
    public record Jwt(String secret, Duration ttl) {}

    public record Chat(RateLimit rateLimit) {}

    public record RateLimit(int burst, double refillPerSecond) {}

    public record Seed(boolean enabled) {}
}
