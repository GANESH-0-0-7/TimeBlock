package com.timeblock.auth.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record Register(
            @NotBlank @Pattern(regexp = "^[a-zA-Z0-9][a-zA-Z0-9-]{1,38}$", message = "must be 2-39 letters, digits or hyphens") String username,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72) String password) {}

    public record Login(@NotBlank String login, @NotBlank @Size(max = 72) String password) {}
    public record Account(UUID id, String username, String email, boolean emailVerified, List<String> roles) {}
    public record Session(String accessToken, long expiresIn, Account user) {}
    public record EmailRequest(@NotBlank @Email String email) {}
    public record ResetPassword(@NotBlank String token, @NotBlank @Size(min = 10, max = 72) String password) {}
    public record TokenValue(@NotBlank String token) {}

    public record CreateToken(@NotBlank @Size(max = 80) String name, @NotEmpty List<String> scopes,
                              @Min(1) @Max(365) Integer expiresInDays) {}
    public record TokenView(UUID id, String name, String prefix, List<String> scopes, Instant expiresAt,
                            Instant lastUsedAt, Instant createdAt) {}
    public record CreatedToken(String token, TokenView details) {}
}
