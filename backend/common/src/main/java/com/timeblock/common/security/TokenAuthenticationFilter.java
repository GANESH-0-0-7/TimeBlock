package com.timeblock.common.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class TokenAuthenticationFilter extends OncePerRequestFilter {
    public static final String INTERNAL_HEADER = "X-Internal-Key";
    private final JwtService jwt;
    private final byte[] internalKey;

    public TokenAuthenticationFilter(JwtService jwt, String internalKey) {
        if (internalKey == null || internalKey.length() < 24) {
            throw new IllegalStateException("TIMEBLOCK_INTERNAL_KEY must be at least 24 characters");
        }
        this.jwt = jwt;
        this.internalKey = internalKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String internal = req.getHeader(INTERNAL_HEADER);
        String header = req.getHeader("Authorization");
        if (internal != null && MessageDigest.isEqual(internalKey, internal.getBytes(StandardCharsets.UTF_8))) {
            authenticate("internal", List.of("INTERNAL"));
        } else if (header != null && header.startsWith("Bearer ")) {
            try {
                CurrentUser user = jwt.parse(header.substring(7));
                authenticate(user, user.roles());
            } catch (JwtException | IllegalArgumentException e) {
                res.sendError(401, "Invalid or expired token");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private void authenticate(Object principal, List<String> roles) {
        var authorities = roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }
}
