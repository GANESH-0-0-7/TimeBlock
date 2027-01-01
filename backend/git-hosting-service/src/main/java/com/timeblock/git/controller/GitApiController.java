package com.timeblock.git.controller;

import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.git.dto.GitDtos;
import com.timeblock.git.event.GitEvents;
import com.timeblock.git.service.GitService;
import com.timeblock.git.service.RepositoryStorage;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Read and write operations for the web UI, authorised per request. */
@RestController
@RequestMapping("/api/v1/git/{owner}/{name}")
public class GitApiController {
    private final RepositoryClient repositories;
    private final RepositoryStorage storage;
    private final GitService git;
    private final GitEvents events;

    public GitApiController(RepositoryClient repositories, RepositoryStorage storage, GitService git, GitEvents events) {
        this.repositories = repositories;
        this.storage = storage;
        this.git = git;
        this.events = events;
    }

    private interface Action<T> { T run(Repository repo, RepoAccess access) throws IOException; }

    private <T> T with(String owner, String name, CurrentUser user, Permission needed, Action<T> action) throws IOException {
        RepoAccess access = repositories.byName(owner, name, CurrentUser.idOf(user));
        if (access.permission() == Permission.NONE) throw ApiException.notFound("Repository not found");
        if (!access.permission().atLeast(needed)) throw ApiException.forbidden("You do not have " + needed + " access");
        try (Repository repo = storage.open(access.storageKey())) {
            return action.run(repo, access);
        }
    }

    private static String refOr(String ref, RepoAccess access) { return ref == null || ref.isBlank() ? access.defaultBranch() : ref; }

    @GetMapping("/tree")
    GitDtos.Tree tree(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                      @RequestParam(required = false) String ref, @RequestParam(defaultValue = "") String path) throws IOException {
        return with(owner, name, user, Permission.READ, (r, a) -> git.tree(r, refOr(ref, a), path));
    }

    @GetMapping("/blob")
    GitDtos.Blob blob(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                      @RequestParam(required = false) String ref, @RequestParam String path) throws IOException {
        return with(owner, name, user, Permission.READ, (r, a) -> git.blob(r, refOr(ref, a), path));
    }

    @GetMapping("/commits")
    List<GitDtos.Commit> commits(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                                 @RequestParam(required = false) String ref, @RequestParam(defaultValue = "") String path,
                                 @RequestParam(defaultValue = "0") int page) throws IOException {
        return with(owner, name, user, Permission.READ, (r, a) -> git.log(r, refOr(ref, a), path, page, 30));
    }

    @GetMapping("/commits/{sha}")
    GitDtos.CommitDetail commit(@PathVariable String owner, @PathVariable String name, @PathVariable String sha,
                                @AuthenticationPrincipal CurrentUser user) throws IOException {
        return with(owner, name, user, Permission.READ, (r, a) -> git.commit(r, sha));
    }

    @GetMapping("/compare")
    GitDtos.Comparison compare(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                               @RequestParam String base, @RequestParam String head) throws IOException {
        return with(owner, name, user, Permission.READ, (r, a) -> git.compare(r, base, head));
    }

    @GetMapping("/branches")
    List<GitDtos.Branch> branches(@PathVariable String owner, @PathVariable String name,
                                  @AuthenticationPrincipal CurrentUser user) throws IOException {
        return with(owner, name, user, Permission.READ, (r, a) -> git.branches(r, a.rules(), a.defaultBranch()));
    }

    @PostMapping("/branches")
    @ResponseStatus(HttpStatus.CREATED)
    void createBranch(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                      @Valid @RequestBody GitDtos.CreateBranch request) throws IOException {
        with(owner, name, user, Permission.WRITE, (r, a) -> {
            git.createBranch(r, request.name(), request.from());
            events.branchUpdated(r, context(a, user), Constants.R_HEADS + request.name(), ObjectId.zeroId(),
                    git.branchTip(r, request.name()));
            return null;
        });
    }

    @DeleteMapping("/branches")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteBranch(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                      @RequestParam String branch) throws IOException {
        with(owner, name, user, Permission.WRITE, (r, a) -> {
            ObjectId old = git.branchTip(r, branch);
            git.deleteBranch(r, branch, a.defaultBranch(), a.rules());
            events.branchUpdated(r, context(a, user), Constants.R_HEADS + branch, old, ObjectId.zeroId());
            return null;
        });
    }

    @GetMapping("/tags")
    List<GitDtos.Tag> tags(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user)
            throws IOException {
        return with(owner, name, user, Permission.READ, (r, a) -> git.tags(r));
    }

    @PostMapping("/tags")
    @ResponseStatus(HttpStatus.CREATED)
    void createTag(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                   @Valid @RequestBody GitDtos.CreateTag request) throws IOException {
        with(owner, name, user, Permission.WRITE, (r, a) -> {
            git.createTag(r, request, user.username());
            return null;
        });
    }

    @DeleteMapping("/tags")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteTag(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                   @RequestParam String tag) throws IOException {
        with(owner, name, user, Permission.WRITE, (r, a) -> {
            git.deleteTag(r, tag);
            return null;
        });
    }

    @PutMapping("/contents")
    GitDtos.MergeResult write(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                              @Valid @RequestBody GitDtos.WriteFile request) throws IOException {
        return with(owner, name, user, Permission.WRITE, (r, a) -> {
            if (a.rules().stream().anyMatch(rule -> rule.requirePullRequest() && rule.matches(request.branch()))) {
                throw ApiException.forbidden("This branch requires a pull request");
            }
            var ref = r.exactRef(Constants.R_HEADS + request.branch());
            ObjectId old = ref == null ? ObjectId.zeroId() : ref.getObjectId();
            String sha = git.writeFile(r, request.branch(), request.path(), request.content(), request.message(), user.username());
            events.branchUpdated(r, context(a, user), Constants.R_HEADS + request.branch(), old, ObjectId.fromString(sha));
            return new GitDtos.MergeResult(sha);
        });
    }

    private static GitEvents.Context context(RepoAccess a, CurrentUser user) {
        return new GitEvents.Context(a.id(), a.fullName(), a.isPrivate(), user.id(), user.username());
    }
}
