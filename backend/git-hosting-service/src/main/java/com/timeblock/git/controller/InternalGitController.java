package com.timeblock.git.controller;

import com.timeblock.git.dto.GitDtos;
import com.timeblock.git.event.GitEvents;
import com.timeblock.git.service.GitService;
import com.timeblock.git.service.RepositoryStorage;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.Repository;
import org.springframework.web.bind.annotation.*;

/** Service-to-service only; callers have already authorised the user. */
@RestController
@RequestMapping("/internal/git/repositories")
public class InternalGitController {
    private final RepositoryStorage storage;
    private final GitService git;
    private final GitEvents events;

    public InternalGitController(RepositoryStorage storage, GitService git, GitEvents events) {
        this.storage = storage;
        this.git = git;
        this.events = events;
    }

    @PostMapping
    void init(@RequestBody GitDtos.Init request) throws IOException {
        storage.create(request.storageKey(), request.defaultBranch());
        if (request.readme() != null) {
            try (Repository repo = storage.open(request.storageKey())) {
                git.writeFile(repo, request.defaultBranch(), "README.md", request.readme(), "Initial commit", request.authorName());
            }
        }
    }

    @PostMapping("/{key}/fork/{newKey}")
    void fork(@PathVariable String key, @PathVariable String newKey) throws IOException { storage.fork(key, newKey); }

    @PutMapping("/{key}/head")
    void head(@PathVariable String key, @RequestParam String branch) throws IOException {
        try (Repository repo = storage.open(key)) {
            git.setHead(repo, branch);
        }
    }

    @DeleteMapping("/{key}")
    void delete(@PathVariable String key) throws IOException { storage.delete(key); }

    @GetMapping("/{key}/compare")
    GitDtos.Comparison compare(@PathVariable String key, @RequestParam String base, @RequestParam String head) throws IOException {
        try (Repository repo = storage.open(key)) {
            git.branchTip(repo, base);
            git.branchTip(repo, head);
            return git.compare(repo, base, head);
        }
    }

    /** History of every branch, used to rebuild analytics indexes. */
    @GetMapping("/{key}/history")
    List<GitDtos.Commit> history(@PathVariable String key) throws IOException {
        try (Repository repo = storage.open(key)) {
            var seen = new java.util.LinkedHashMap<String, GitDtos.Commit>();
            for (var ref : repo.getRefDatabase().getRefsByPrefix(Constants.R_HEADS)) {
                git.log(repo, Repository.shortenRefName(ref.getName()), "", 0, 5000).forEach(c -> seen.putIfAbsent(c.sha(), c));
            }
            return List.copyOf(seen.values());
        }
    }

    @PostMapping("/{key}/merge")
    GitDtos.MergeResult merge(@PathVariable String key, @RequestBody GitDtos.Merge request) throws IOException {
        try (Repository repo = storage.open(key)) {
            var old = git.branchTip(repo, request.base());
            String sha = git.merge(repo, request);
            var context = new GitEvents.Context(UUID.fromString(request.repositoryId()), request.repository(),
                    request.isPrivate(), UUID.fromString(request.actorId()), request.authorName());
            events.branchUpdated(repo, context, Constants.R_HEADS + request.base(), old, org.eclipse.jgit.lib.ObjectId.fromString(sha));
            return new GitDtos.MergeResult(sha);
        }
    }
}
