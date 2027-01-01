package com.timeblock.auth.service;

import com.timeblock.auth.config.AuthProperties;
import com.timeblock.auth.dto.AuthDtos;
import com.timeblock.auth.entity.OneTimeToken;
import com.timeblock.auth.entity.OneTimeToken.Purpose;
import com.timeblock.auth.entity.RefreshToken;
import com.timeblock.auth.entity.User;
import com.timeblock.auth.mapper.AuthMapper;
import com.timeblock.auth.repository.OneTimeTokenRepository;
import com.timeblock.auth.repository.RefreshTokenRepository;
import com.timeblock.auth.repository.UserRepository;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.Outbox;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.common.security.JwtService;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuthService {
    /** Names that would collide with routes. */
    private static final Set<String> RESERVED = Set.of("api", "git", "internal", "admin", "login", "register",
            "oauth2", "actuator", "settings", "explore", "developers", "new", "assets", "ui", "dashboard",
            "notifications", "analytics", "forgot-password", "reset-password", "verify-email", "oauth");

    public record Issued(AuthDtos.Session session, String refreshToken) {}

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final OneTimeTokenRepository oneTimeTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AuthProperties props;
    private final MailService mail;
    private final Outbox outbox;
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, OneTimeTokenRepository oneTimeTokens,
                       PasswordEncoder encoder, JwtService jwt, AuthProperties props, MailService mail, Outbox outbox) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.oneTimeTokens = oneTimeTokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.mail = mail;
        this.outbox = outbox;
        this.dummyHash = encoder.encode("timing-equaliser");
    }

    public Issued register(AuthDtos.Register request) {
        String username = request.username().toLowerCase();
        if (RESERVED.contains(username)) throw ApiException.conflict("That username is reserved");
        if (users.findByUsernameIgnoreCase(username).isPresent()) throw ApiException.conflict("Username is taken");
        if (users.findByEmailIgnoreCase(request.email()).isPresent()) throw ApiException.conflict("Email is already registered");
        User user = createUser(username, request.email().toLowerCase(), encoder.encode(request.password()), false);
        mail.sendLink(user.getEmail(), "Verify your email", "/verify-email",
                oneTime(user.getId(), Purpose.VERIFY, Duration.ofDays(2)));
        return issue(user, UUID.randomUUID());
    }

    public User createUser(String username, String email, String passwordHash, boolean verified) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordHash);
        user.setEmailVerified(verified);
        users.saveAndFlush(user);
        outbox.add(DomainEvent.of("UserRegistered", user.getId(), username, Map.of("username", username)));
        return user;
    }

    public Issued login(AuthDtos.Login request) {
        User user = (request.login().contains("@") ? users.findByEmailIgnoreCase(request.login())
                : users.findByUsernameIgnoreCase(request.login())).orElse(null);
        String hash = user == null || user.getPasswordHash() == null ? dummyHash : user.getPasswordHash();
        boolean matches = encoder.matches(request.password(), hash);
        if (user == null || !matches || !user.isEnabled()) throw ApiException.unauthorized("Invalid credentials");
        if (props.requireVerifiedEmail() && !user.isEmailVerified()) throw ApiException.forbidden("Verify your email first");
        return issue(user, UUID.randomUUID());
    }

    /** Rotates the refresh token. Replaying a rotated token revokes the whole session family. */
    @Transactional(noRollbackFor = ApiException.class)
    public Issued refresh(String raw) {
        if (raw == null) throw ApiException.unauthorized("Not signed in");
        RefreshToken token = refreshTokens.findByTokenHash(Secrets.hash(raw))
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (token.getRevokedAt() != null) {
            refreshTokens.revokeFamily(token.getFamilyId());
            throw ApiException.unauthorized("Session revoked");
        }
        if (token.getExpiresAt().isBefore(Instant.now())) throw ApiException.unauthorized("Session expired");
        token.setRevokedAt(Instant.now());
        User user = users.findById(token.getUserId()).filter(User::isEnabled)
                .orElseThrow(() -> ApiException.unauthorized("Account disabled"));
        return issue(user, token.getFamilyId());
    }

    public void logout(String raw) {
        if (raw == null) return;
        refreshTokens.findByTokenHash(Secrets.hash(raw)).ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId()));
    }

    public void requestPasswordReset(String email) {
        users.findByEmailIgnoreCase(email).ifPresent(u -> mail.sendLink(u.getEmail(), "Reset your password",
                "/reset-password", oneTime(u.getId(), Purpose.RESET, Duration.ofMinutes(30))));
    }

    public void resetPassword(AuthDtos.ResetPassword request) {
        User user = consume(request.token(), Purpose.RESET);
        user.setPasswordHash(encoder.encode(request.password()));
        user.setEmailVerified(true);
        refreshTokens.revokeUser(user.getId());
    }

    public void verifyEmail(String token) { consume(token, Purpose.VERIFY).setEmailVerified(true); }

    public Issued exchangeOAuthCode(String code) { return issue(consume(code, Purpose.OAUTH), UUID.randomUUID()); }

    public String oneTime(UUID userId, Purpose purpose, Duration ttl) {
        String raw = Secrets.random("tbo_");
        OneTimeToken token = new OneTimeToken();
        token.setUserId(userId);
        token.setPurpose(purpose);
        token.setTokenHash(Secrets.hash(raw));
        token.setExpiresAt(Instant.now().plus(ttl));
        oneTimeTokens.save(token);
        return raw;
    }

    private User consume(String raw, Purpose purpose) {
        OneTimeToken token = oneTimeTokens.findByTokenHashAndPurpose(Secrets.hash(raw), purpose)
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("This link is invalid or has expired"));
        token.setUsedAt(Instant.now());
        return users.findById(token.getUserId()).orElseThrow(() -> ApiException.badRequest("Account no longer exists"));
    }

    private Issued issue(User user, UUID family) {
        String raw = Secrets.random("tbr_");
        RefreshToken token = new RefreshToken();
        token.setUserId(user.getId());
        token.setFamilyId(family);
        token.setTokenHash(Secrets.hash(raw));
        token.setExpiresAt(Instant.now().plus(props.refreshTtl()));
        refreshTokens.save(token);
        String access = jwt.issue(new CurrentUser(user.getId(), user.getUsername(), user.roleNames()), props.accessTtl());
        return new Issued(new AuthDtos.Session(access, props.accessTtl().toSeconds(), AuthMapper.account(user)), raw);
    }
}
