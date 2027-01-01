package com.timeblock.gateway.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Edge checks: internal endpoints are unreachable, and bad bearer tokens are rejected early.
 * Git clients use Basic auth, which passes through to the Git hosting service.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class JwtGatewayFilter implements WebFilter {
    private final SecretKey key;

    public JwtGatewayFilter(@Value("${timeblock.security.jwt-secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (path.equals("/internal") || path.startsWith("/internal/")) {
            return reject(exchange, HttpStatus.NOT_FOUND);
        }
        String auth = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        // Auth endpoints stay reachable with a stale token so that clients can refresh.
        if (auth != null && auth.startsWith("Bearer ") && !path.startsWith("/api/v1/auth/")) {
            try {
                Jwts.parser().verifyWith(key).build().parseSignedClaims(auth.substring(7));
            } catch (JwtException | IllegalArgumentException e) {
                return reject(exchange, HttpStatus.UNAUTHORIZED);
            }
        }
        return chain.filter(exchange);
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }
}
