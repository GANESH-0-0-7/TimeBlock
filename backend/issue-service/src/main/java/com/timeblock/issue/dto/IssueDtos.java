package com.timeblock.issue.dto;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class IssueDtos {
    private IssueDtos() {}

    public record Row(UUID id, UUID repositoryId, String repositoryName, int number, String title, String body,
                      UUID authorId, String authorName, String status, String priority,
                      OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
    public record Issue(Row issue, List<String> labels, List<String> assignees) {}
    public record Comment(UUID id, String authorName, String body, OffsetDateTime createdAt) {}
    public record Detail(Issue issue, List<Comment> comments, boolean canEdit, boolean canTriage, boolean canDelete) {}

    public record Create(@NotBlank @Size(max = 200) String title, @Size(max = 20000) String body,
                         @Pattern(regexp = "LOW|MEDIUM|HIGH|CRITICAL") String priority,
                         @Size(max = 10) List<@NotBlank @Size(max = 40) String> labels,
                         @Size(max = 10) List<@NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{1,39}$") String> assignees) {}
    public record Update(@Size(min = 1, max = 200) String title, @Size(max = 20000) String body,
                         @Pattern(regexp = "OPEN|CLOSED") String status,
                         @Pattern(regexp = "LOW|MEDIUM|HIGH|CRITICAL") String priority,
                         @Size(max = 10) List<@NotBlank @Size(max = 40) String> labels,
                         @Size(max = 10) List<@NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{1,39}$") String> assignees) {}
    public record NewComment(@NotBlank @Size(max = 10000) String body) {}
}
