package com.timeblock.repository.controller;

import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.exception.ApiException;
import com.timeblock.repository.repository.RepoRelations;
import com.timeblock.repository.repository.RepoRepository;
import com.timeblock.repository.service.RepoService;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/repositories")
public class InternalRepoController {
    private final RepoRepository repos;
    private final RepoRelations relations;
    private final RepoService service;

    public InternalRepoController(RepoRepository repos, RepoRelations relations, RepoService service) {
        this.repos = repos;
        this.relations = relations;
        this.service = service;
    }

    @GetMapping("/by-name/{owner}/{name}")
    RepoAccess byName(@PathVariable String owner, @PathVariable String name, @RequestParam(required = false) UUID userId) {
        return repos.findByOwnerNameIgnoreCaseAndNameIgnoreCase(owner, name).map(r -> service.access(r, userId))
                .orElseThrow(() -> ApiException.notFound("Repository not found"));
    }

    @GetMapping("/{id}")
    RepoAccess byId(@PathVariable UUID id, @RequestParam(required = false) UUID userId) {
        return repos.findById(id).map(r -> service.access(r, userId))
                .orElseThrow(() -> ApiException.notFound("Repository not found"));
    }

    @GetMapping("/{id}/watchers")
    List<UUID> watchers(@PathVariable UUID id) {
        var repo = repos.findById(id).orElseThrow(() -> ApiException.notFound("Repository not found"));
        // Watchers who have since lost access must not be notified.
        return relations.watchers(id).stream().filter(u -> service.permissionOf(repo, u) != Permission.NONE).toList();
    }

    @PutMapping("/{id}/permissions/{userId}")
    void grant(@PathVariable UUID id, @PathVariable UUID userId, @RequestParam Permission role, @RequestParam String source) {
        relations.grant(id, userId, role, source);
    }

    @DeleteMapping("/{id}/permissions/{userId}")
    void revoke(@PathVariable UUID id, @PathVariable UUID userId, @RequestParam String source) {
        relations.revoke(id, userId, source);
    }
}
