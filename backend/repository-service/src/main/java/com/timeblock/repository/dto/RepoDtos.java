package com.timeblock.repository.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RepoDtos {
    private RepoDtos() {}

    static final String NAME = "^(?!\\.)(?!.*\\.git$)[A-Za-z0-9._-]{1,100}$";
    static final String NAME_MESSAGE = "may contain letters, digits, '.', '_' and '-', and must not end in .git";

    public record Create(@NotBlank @Pattern(regexp = NAME, message = NAME_MESSAGE) String name,
                         @Size(max = 350) String description, boolean isPrivate, boolean initReadme) {}

    public record Update(@Size(max = 350) String description, Boolean isPrivate,
                         @Size(max = 100) String defaultBranch) {}

    public record Fork(@Pattern(regexp = NAME, message = NAME_MESSAGE) String name) {}

    public record Rule(@NotBlank @Size(max = 100) String pattern, boolean requirePullRequest,
                       @Min(0) @Max(10) int requiredApprovals, boolean allowForcePush) {}

    public record Repository(UUID id, UUID ownerId, String owner, String name, String description, boolean isPrivate,
                             String defaultBranch, String cloneUrl, long stars, long forks, long watchers,
                             String forkedFrom, Instant createdAt, Instant updatedAt) {}

    public record Detail(Repository repository, String permission, boolean starred, boolean watching) {}
    public record Page(List<Repository> items, long total, int page) {}
    public record Member(UUID userId, String role, String source) {}
}
