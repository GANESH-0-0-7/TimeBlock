package com.timeblock.issue.controller;

import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.issue.dto.IssueDtos.*;
import com.timeblock.issue.service.IssueService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/issues")
public class IssueController {
    private final IssueService service;

    public IssueController(IssueService service) { this.service = service; }

    @GetMapping("/assigned")
    List<Issue> assigned(@AuthenticationPrincipal CurrentUser user) {
        if (user == null) throw ApiException.unauthorized("Authentication required");
        return service.assigned(user);
    }

    @GetMapping("/{owner}/{name}")
    List<Issue> list(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                     @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String label,
                     @RequestParam(defaultValue = "") String q) {
        return service.list(owner, name, user, status, label, q);
    }

    @PostMapping("/{owner}/{name}")
    @ResponseStatus(HttpStatus.CREATED)
    Issue create(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
                 @Valid @RequestBody Create request) {
        return service.create(owner, name, user, request);
    }

    @GetMapping("/{owner}/{name}/{number}")
    Detail detail(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                  @AuthenticationPrincipal CurrentUser user) {
        return service.detail(owner, name, number, user);
    }

    @PatchMapping("/{owner}/{name}/{number}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody Update request) {
        service.update(owner, name, number, user, request);
    }

    @PostMapping("/{owner}/{name}/{number}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    void comment(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                 @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody NewComment request) {
        service.comment(owner, name, number, user, request.body());
    }

    @DeleteMapping("/{owner}/{name}/{number}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String owner, @PathVariable String name, @PathVariable int number,
                @AuthenticationPrincipal CurrentUser user) {
        service.delete(owner, name, number, user);
    }
}
