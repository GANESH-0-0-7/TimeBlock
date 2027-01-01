package com.timeblock.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
public class RefreshToken {
    @Id private UUID id = UUID.randomUUID();
    private UUID userId;
    private UUID familyId;
    @Column(columnDefinition = "bpchar(64)") private String tokenHash;
    private Instant expiresAt;
    private Instant revokedAt;
    private Instant createdAt = Instant.now();
}
