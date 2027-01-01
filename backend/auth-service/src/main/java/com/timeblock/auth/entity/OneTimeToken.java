package com.timeblock.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "email_verification_tokens")
@Getter
@Setter
public class OneTimeToken {
    public enum Purpose { VERIFY, RESET, OAUTH }

    @Id private UUID id = UUID.randomUUID();
    private UUID userId;
    @Enumerated(EnumType.STRING) private Purpose purpose;
    @Column(columnDefinition = "bpchar(64)") private String tokenHash;
    private Instant expiresAt;
    private Instant usedAt;
    private Instant createdAt = Instant.now();
}
