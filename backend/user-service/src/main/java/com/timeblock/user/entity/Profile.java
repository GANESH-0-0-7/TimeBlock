package com.timeblock.user.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "user_profiles")
@Getter
@Setter
public class Profile {
    @Id private UUID userId;
    private String username;
    private String displayName;
    private String bio;
    private String location;
    private String website;
    private byte[] avatar;
    private String avatarType;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_skills", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "skill")
    private Set<String> skills = new HashSet<>();

    @PreUpdate
    void touch() { updatedAt = Instant.now(); }
}
