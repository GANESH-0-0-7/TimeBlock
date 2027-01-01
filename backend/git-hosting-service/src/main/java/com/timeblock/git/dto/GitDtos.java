package com.timeblock.git.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

public final class GitDtos {
    private GitDtos() {}

    public record Commit(String sha, String message, String authorName, String authorEmail, Instant date, List<String> parents) {}
    public record Entry(String name, String path, String type, long size) {}
    public record Tree(boolean empty, String ref, List<Entry> entries, Commit lastCommit) {}
    public record Blob(String path, long size, boolean binary, boolean truncated, String content) {}
    public record FileDiff(String path, String oldPath, String changeType, int additions, int deletions, String patch) {}
    public record CommitDetail(Commit commit, List<FileDiff> files) {}
    public record Branch(String name, String sha, boolean isDefault, boolean isProtected, int ahead, int behind) {}
    public record Tag(String name, String sha, String message) {}
    public record Comparison(String baseSha, String headSha, String mergeBase, int ahead, int behind,
                             boolean mergeable, List<String> conflicts, List<Commit> commits, List<FileDiff> files) {}

    public record CreateBranch(@NotBlank @Size(max = 100) String name, @NotBlank String from) {}
    public record CreateTag(@NotBlank @Size(max = 100) String name, @NotBlank String ref, @Size(max = 500) String message) {}
    public record WriteFile(@NotBlank String branch, @NotBlank @Size(max = 400) String path,
                            @NotNull @Size(max = 500_000) String content, @NotBlank @Size(max = 500) String message) {}
    public record Init(String storageKey, String defaultBranch, String readme, String authorName) {}
    public record Merge(String base, String head, String expectedHead, String message, String strategy,
                        String authorName, String repositoryId, String repository, boolean isPrivate, String actorId) {}
    public record MergeResult(String sha) {}
}
