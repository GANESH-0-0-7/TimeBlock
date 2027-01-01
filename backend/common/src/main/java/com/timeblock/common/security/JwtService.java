package com.timeblock.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;

public class JwtService {
    private final SecretKey key;

    public JwtService(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("TIMEBLOCK_JWT_SECRET must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String issue(CurrentUser user, Duration ttl) {
        Instant now = Instant.now();
        return Jwts.builder().subject(user.id().toString())
                .claim("username", user.username()).claim("roles", user.roles())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plus(ttl)))
                .signWith(key).compact();
    }

    /** Throws io.jsonwebtoken.JwtException when invalid or expired. */
    @SuppressWarnings("unchecked")
    public CurrentUser parse(String token) {
        Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new CurrentUser(UUID.fromString(c.getSubject()), c.get("username", String.class),
                (List<String>) c.get("roles", List.class));
    }
}
