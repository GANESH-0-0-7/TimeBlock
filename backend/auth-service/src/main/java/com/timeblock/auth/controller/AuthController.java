package com.timeblock.auth.controller;

import com.timeblock.auth.config.AuthProperties;
import com.timeblock.auth.dto.AuthDtos;
import com.timeblock.auth.mapper.AuthMapper;
import com.timeblock.auth.repository.UserRepository;
import com.timeblock.auth.service.AccessTokenService;
import com.timeblock.auth.service.AuthService;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private static final String COOKIE = "tb_refresh";
    private final AuthService auth;
    private final AccessTokenService tokens;
    private final UserRepository users;
    private final AuthProperties props;

    public AuthController(AuthService auth, AccessTokenService tokens, UserRepository users, AuthProperties props) {
        this.auth = auth;
        this.tokens = tokens;
        this.users = users;
        this.props = props;
    }

    @PostMapping("/register")
    ResponseEntity<AuthDtos.Session> register(@Valid @RequestBody AuthDtos.Register request) {
        return session(HttpStatus.CREATED, auth.register(request));
    }

    @PostMapping("/login")
    ResponseEntity<AuthDtos.Session> login(@Valid @RequestBody AuthDtos.Login request) {
        return session(HttpStatus.OK, auth.login(request));
    }

    @PostMapping("/refresh")
    ResponseEntity<AuthDtos.Session> refresh(@CookieValue(name = COOKIE, required = false) String token) {
        return session(HttpStatus.OK, auth.refresh(token));
    }

    @PostMapping("/oauth/exchange")
    ResponseEntity<AuthDtos.Session> exchange(@Valid @RequestBody AuthDtos.TokenValue request) {
        return session(HttpStatus.OK, auth.exchangeOAuthCode(request.token()));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token) {
        auth.logout(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void forgot(@Valid @RequestBody AuthDtos.EmailRequest request) { auth.requestPasswordReset(request.email()); }

    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@Valid @RequestBody AuthDtos.ResetPassword request) { auth.resetPassword(request); }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verify(@Valid @RequestBody AuthDtos.TokenValue request) { auth.verifyEmail(request.token()); }

    @GetMapping("/me")
    AuthDtos.Account me(@AuthenticationPrincipal CurrentUser user) {
        return users.findById(user.id()).map(AuthMapper::account).orElseThrow(() -> ApiException.notFound("Account not found"));
    }

    @GetMapping("/tokens")
    List<AuthDtos.TokenView> tokens(@AuthenticationPrincipal CurrentUser user) { return tokens.list(user.id()); }

    @PostMapping("/tokens")
    @ResponseStatus(HttpStatus.CREATED)
    AuthDtos.CreatedToken createToken(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody AuthDtos.CreateToken request) {
        return tokens.create(user.id(), request);
    }

    @DeleteMapping("/tokens/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) { tokens.revoke(user.id(), id); }

    private ResponseEntity<AuthDtos.Session> session(HttpStatus status, AuthService.Issued issued) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookie(issued.refreshToken(), props.refreshTtl()))
                .body(issued.session());
    }

    private String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(props.secureCookie()).sameSite("Strict")
                .path("/api/v1/auth").maxAge(maxAge).build().toString();
    }
}
