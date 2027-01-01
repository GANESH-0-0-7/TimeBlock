package com.timeblock.common.dto;

import java.util.List;
import java.util.UUID;

/** Internal-only view of a repository together with one user's permission on it. */
public record RepoAccess(UUID id, UUID ownerId, String ownerName, String name, String storageKey,
                         boolean isPrivate, String defaultBranch, Permission permission, List<BranchRule> rules) {
    public String fullName() { return ownerName + "/" + name; }
}
