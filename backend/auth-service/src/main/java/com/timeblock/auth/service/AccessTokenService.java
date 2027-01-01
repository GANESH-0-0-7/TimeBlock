package com.timeblock.auth.service;

import com.timeblock.auth.dto.AuthDtos;
import com.timeblock.auth.entity.PersonalAccessToken;
import com.timeblock.auth.entity.User;
import com.timeblock.auth.mapper.AuthMapper;
import com.timeblock.auth.repository.PersonalAccessTokenRepository;
import com.timeblock.auth.repository.UserRepository;
import com.timeblock.common.client.AuthClient.TokenIdentity;
import com.timeblock.common.exception.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AccessTokenService {
    private static final Set<String> SCOPES = Set.of("repo:read", "repo:write");
    private final PersonalAccessTokenRepository tokens;
    private final UserRepository users;

    public AccessTokenService(PersonalAccessTokenRepository tokens, UserRepository users) {
        this.tokens = tokens;
        this.users = users;
    }

    public AuthDtos.CreatedToken create(UUID userId, AuthDtos.CreateToken request) {
        if (!SCOPES.containsAll(request.scopes())) throw ApiException.badRequest("Unknown scope");
        String raw = Secrets.random("tbp_");
        PersonalAccessToken token = new PersonalAccessToken();
        token.setUserId(userId);
        token.setName(request.name());
        token.setTokenHash(Secrets.hash(raw));
        token.setPrefix(raw.substring(0, 10));
        token.setScopes(String.join(",", request.scopes().stream().distinct().toList()));
        if (request.expiresInDays() != null) {
            token.setExpiresAt(Instant.now().plus(Duration.ofDays(request.expiresInDays())));
        }
        tokens.save(token);
        return new AuthDtos.CreatedToken(raw, AuthMapper.token(token));
    }

    @Transactional(readOnly = true)
    public List<AuthDtos.TokenView> list(UUID userId) {
        return tokens.findByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(userId).stream().map(AuthMapper::token).toList();
    }

    public void revoke(UUID userId, UUID id) {
        PersonalAccessToken token = tokens.findById(id).filter(t -> t.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Token not found"));
        token.setRevokedAt(Instant.now());
    }

    public TokenIdentity verify(String username, String raw) {
        PersonalAccessToken token = tokens.findByTokenHash(Secrets.hash(raw)).filter(t -> t.usable(Instant.now()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid token"));
        User user = users.findById(token.getUserId())
                .filter(u -> u.isEnabled() && u.getUsername().equalsIgnoreCase(username))
                .orElseThrow(() -> ApiException.unauthorized("Invalid token"));
        token.setLastUsedAt(Instant.now());
        return new TokenIdentity(user.getId(), user.getUsername(), token.scopeList());
    }
}
