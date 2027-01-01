package com.timeblock.collaboration.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class CollabDtos {
    private CollabDtos() {}

    public record Comparison(String baseSha, String headSha, String mergeBase, int ahead, int behind, boolean mergeable,
                             List<String> conflicts, List<JsonNode> commits, List<JsonNode> files) {}

    public record PullRequest(UUID id, UUID repositoryId, String repositoryName, int number, String title, String description,
                              UUID authorId, String authorName, String baseBranch, String headBranch, String status,
                              String mergeSha, String mergedBy, OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
    public record Review(UUID id, UUID reviewerId, String reviewerName, String state, String body, String commitSha,
                         boolean authoritative, OffsetDateTime createdAt) {}
    public record Comment(UUID id, UUID authorId, String authorName, String path, Integer line, String body, OffsetDateTime createdAt) {}
    public record PullDetail(PullRequest pull, Comparison comparison, List<Review> reviews, List<Comment> comments,
                             int approvals, int requiredApprovals, List<String> blockers, boolean canMerge) {}

    public record OpenPull(@NotBlank @Size(max = 200) String title, @Size(max = 10000) String description,
                           @NotBlank String base, @NotBlank String head) {}
    public record NewReview(@NotBlank @Pattern(regexp = "APPROVED|CHANGES_REQUESTED|COMMENTED") String state,
                            @Size(max = 10000) String body, @NotBlank String commitSha) {}
    public record NewComment(@NotBlank @Size(max = 10000) String body, @Size(max = 400) String path, @Min(1) Integer line) {}
    public record MergeRequest(@Pattern(regexp = "merge|squash") String strategy, @NotBlank String expectedHead) {}
    public record State(@NotBlank @Pattern(regexp = "OPEN|CLOSED") String status) {}

    public record Discussion(UUID id, String title, String body, UUID authorId, String authorName, OffsetDateTime createdAt) {}
    public record DiscussionDetail(Discussion discussion, List<Comment> comments) {}
    public record NewDiscussion(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 20000) String body) {}

    public record Collaborator(UUID userId, String username, String role) {}
    public record AddCollaborator(@NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{1,39}$") String username, @NotBlank @Pattern(regexp = "READ|WRITE|ADMIN") String role) {}

    public record Team(UUID id, String name, UUID ownerId, List<String> members, List<String> repositories) {}
    public record NewTeam(@NotBlank @Size(max = 80) String name) {}
    public record Member(@NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{1,39}$") String username) {}
    public record TeamRepo(@NotBlank String owner, @NotBlank String name, @NotBlank @Pattern(regexp = "READ|WRITE|ADMIN") String role) {}
}
