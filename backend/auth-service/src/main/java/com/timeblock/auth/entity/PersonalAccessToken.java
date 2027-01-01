package com.timeblock.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "personal_access_tokens")
@Getter
@Setter
public class PersonalAccessToken {
    @Id private UUID id = UUID.randomUUID();
    private UUID userId;
    private String name;
    @Column(columnDefinition = "bpchar(64)") private String tokenHash;
    private String prefix;
    private String scopes;
    private Instant expiresAt;
    private Instant revokedAt;
    private Instant lastUsedAt;
    private Instant createdAt = Instant.now();

    public List<String> scopeList() { return List.of(scopes.split(",")); }

    public boolean usable(Instant now) { return revokedAt == null && (expiresAt == null || expiresAt.isAfter(now)); }
}
