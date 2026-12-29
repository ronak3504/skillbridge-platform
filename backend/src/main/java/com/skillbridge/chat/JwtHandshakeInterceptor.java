package com.skillbridge.chat;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * Rejects the HTTP upgrade with 401 unless it carries a valid JWT.
 *
 * <p>The browser WebSocket API cannot set headers, so the token may arrive as an extra subprotocol
 * entry, {@code bearer.<jwt>}. Unlike a query parameter, that does not end up in URLs and access logs.
 * Other clients can send a normal Authorization header.
 */
@Component
public class JwtHandshakeInterceptor implements HandshakeInterceptor {
    public static final String PRINCIPAL = "skillbridge.principal";
    public static final String EXPIRES_AT = "skillbridge.expiresAt";

    private static final String PROTOCOL_PREFIX = "bearer.";
    private static final String HEADER_PREFIX = "Bearer ";

    private final JwtDecoder decoder;

    public JwtHandshakeInterceptor(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    private record ChatPrincipal(String userId) implements Principal {
        @Override
        public String getName() {
            return userId;
        }
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Map<String, Object> attributes) {
        String token = extractToken(request.getHeaders());
        if (token != null) {
            try {
                Jwt jwt = decoder.decode(token);
                attributes.put(PRINCIPAL, new ChatPrincipal(jwt.getSubject()));
                attributes.put(EXPIRES_AT, jwt.getExpiresAt());
                return true;
            } catch (JwtException e) {
                // Falls through to the 401 below.
            }
        }
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler handler, Exception exception) {}

    private static String extractToken(HttpHeaders headers) {
        String authorization = headers.getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.startsWith(HEADER_PREFIX)) {
            return authorization.substring(HEADER_PREFIX.length());
        }
        List<String> protocols = new WebSocketHttpHeaders(headers).getSecWebSocketProtocol();
        return protocols.stream()
                .filter(p -> p.startsWith(PROTOCOL_PREFIX))
                .map(p -> p.substring(PROTOCOL_PREFIX.length()))
                .findFirst().orElse(null);
    }
}
