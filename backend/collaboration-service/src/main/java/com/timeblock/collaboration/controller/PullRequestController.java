package com.timeblock.collaboration.controller;

import com.timeblock.collaboration.dto.CollabDtos.*;
import com.timeblock.collaboration.repository.PullRequestRepository;
import com.timeblock.collaboration.service.PullRequestService;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/collab")
public class PullRequestController {
    private final PullRequestService service;
    private final PullRequestRepository pulls;
    private final RepositoryClient repositories;

    public PullRequestController(PullRequestService service, PullRequestRepository pulls, RepositoryClient repositories) {
        this.service = service;
        this.pulls = pulls;
        this.repositories = repositories;
    }

    @GetMapping("/pulls/mine")
    List<PullRequest> mine(@AuthenticationPrincipal CurrentUser user) {
        if (user == null) return List.of();
        return pulls.openByAuthor(user.id()).stream().filter(p -> {
            try {
                return repositories.byId(p.repositoryId(), user.id()).permission() != Permission.NONE;
            } catch (feign.FeignException.NotFound e) {
                return false;
            }
        }).toList();
    }

    @GetMapping("/{owner}/{name}/pulls")
    List<PullRequest> list(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                           @RequestParam(defaultValue = "") String status) {
        return service.list(owner, name, user, status);
    }

    @PostMapping("/{owner}/{name}/pulls")
    @ResponseStatus(HttpStatus.CREATED)
    PullRequest open(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                     @Valid @RequestBody OpenPull request) {
        return service.open(owner, name, user, request);
    }

    @GetMapping("/{owner}/{name}/pulls/{number}")
    PullDetail detail(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                      @AuthenticationPrincipal CurrentUser user) {
        return service.detail(owner, name, number, user);
    }

    @PostMapping("/{owner}/{name}/pulls/{number}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    void review(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody NewReview request) {
        service.review(owner, name, number, user, request);
    }

    @PostMapping("/{owner}/{name}/pulls/{number}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    void comment(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                 @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody NewComment request) {
        service.comment(owner, name, number, user, request);
    }

    @PatchMapping("/{owner}/{name}/pulls/{number}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void state(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
               @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody State request) {
        service.setState(owner, name, number, user, request.status());
    }

    @PostMapping("/{owner}/{name}/pulls/{number}/merge")
    Map<String, String> merge(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                              @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody MergeRequest request) {
        return Map.of("sha", service.merge(owner, name, number, user, request));
    }
}
