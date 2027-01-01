package com.timeblock.repository.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "repositories")
@Getter
@Setter
public class Repo {
    @Id private UUID id = UUID.randomUUID();
    private UUID ownerId;
    private String ownerName;
    private String name;
    private String description;
    @Column(name = "is_private") private boolean privateRepo;
    private String defaultBranch = "main";
    private UUID storageKey = UUID.randomUUID();
    private UUID forkedFromId;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() { updatedAt = Instant.now(); }
}
