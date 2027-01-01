package com.timeblock.repository.controller;

import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.repository.dto.RepoDtos;
import com.timeblock.repository.service.RepoService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/repos")
public class RepoController {
    private final RepoService service;

    public RepoController(RepoService service) { this.service = service; }

    @GetMapping
    RepoDtos.Page search(@AuthenticationPrincipal CurrentUser user, @RequestParam(defaultValue = "") String owner,
                         @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "false") boolean mine,
                         @RequestParam(defaultValue = "0") int page) {
        return service.search(user, owner, q, mine, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RepoDtos.Repository create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody RepoDtos.Create request) {
        return service.create(user, request);
    }

    @GetMapping("/{owner}/{name}")
    RepoDtos.Detail get(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        return service.get(owner, name, user);
    }

    @PatchMapping("/{owner}/{name}")
    RepoDtos.Repository update(@PathVariable String owner, @PathVariable String name,
                               @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody RepoDtos.Update request) {
        return service.update(owner, name, user, request);
    }

    @DeleteMapping("/{owner}/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        service.delete(owner, name, user);
    }

    @PostMapping("/{owner}/{name}/fork")
    @ResponseStatus(HttpStatus.CREATED)
    RepoDtos.Repository fork(@PathVariable String owner, @PathVariable String name,
                             @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody RepoDtos.Fork request) {
        return service.fork(user, owner, name, request);
    }

    @PutMapping("/{owner}/{name}/star")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void star(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        service.star(owner, name, user, true);
    }

    @DeleteMapping("/{owner}/{name}/star")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unstar(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        service.star(owner, name, user, false);
    }

    @PutMapping("/{owner}/{name}/watch")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void watch(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        service.watch(owner, name, user, true);
    }

    @DeleteMapping("/{owner}/{name}/watch")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unwatch(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        service.watch(owner, name, user, false);
    }

    @GetMapping("/{owner}/{name}/protections")
    List<BranchRule> rules(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        return service.rules(owner, name, user);
    }

    @PutMapping("/{owner}/{name}/protections")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void saveRule(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                  @Valid @RequestBody RepoDtos.Rule rule) {
        service.saveRule(owner, name, user, rule);
    }

    @DeleteMapping("/{owner}/{name}/protections")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteRule(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                    @RequestParam String pattern) {
        service.deleteRule(owner, name, user, pattern);
    }
}
