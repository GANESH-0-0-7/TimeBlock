package com.timeblock.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
public class User {
    @Id private UUID id = UUID.randomUUID();
    private String username;
    private String email;
    private String passwordHash;
    private boolean emailVerified;
    private boolean enabled = true;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role_id")
    private Set<Short> roleIds = new HashSet<>(Set.of((short) 1));

    public List<String> roleNames() {
        var names = new ArrayList<String>();
        if (roleIds.contains((short) 1)) names.add("USER");
        if (roleIds.contains((short) 2)) names.add("ADMIN");
        return names;
    }

    @PreUpdate
    void touch() { updatedAt = Instant.now(); }
}
