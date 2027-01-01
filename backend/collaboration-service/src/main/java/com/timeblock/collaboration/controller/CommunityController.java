package com.timeblock.collaboration.controller;

import com.timeblock.collaboration.dto.CollabDtos.*;
import com.timeblock.collaboration.service.CommunityService;
import com.timeblock.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Discussions, collaborators and teams. */
@RestController
@RequestMapping("/api/v1")
public class CommunityController {
    private final CommunityService service;

    public CommunityController(CommunityService service) { this.service = service; }

    @GetMapping("/collab/{owner}/{name}/discussions")
    List<Discussion> discussions(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        return service.discussions(owner, name, user);
    }

    @PostMapping("/collab/{owner}/{name}/discussions")
    @ResponseStatus(HttpStatus.CREATED)
    UUID start(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
               @Valid @RequestBody NewDiscussion request) {
        return service.start(owner, name, user, request);
    }

    @GetMapping("/collab/{owner}/{name}/discussions/{id}")
    DiscussionDetail discussion(@PathVariable String owner, @PathVariable String name, @PathVariable UUID id,
                                @AuthenticationPrincipal CurrentUser user) {
        return service.discussion(owner, name, id, user);
    }

    @PostMapping("/collab/{owner}/{name}/discussions/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    void reply(@PathVariable String owner, @PathVariable String name, @PathVariable UUID id,
               @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody NewComment request) {
        service.reply(owner, name, id, user, request.body());
    }

    @GetMapping("/collab/{owner}/{name}/collaborators")
    List<Collaborator> collaborators(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        return service.collaborators(owner, name, user);
    }

    @PutMapping("/collab/{owner}/{name}/collaborators")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void add(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user,
             @Valid @RequestBody AddCollaborator request) {
        service.addCollaborator(owner, name, user, request);
    }

    @DeleteMapping("/collab/{owner}/{name}/collaborators/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String owner, @PathVariable String name, @PathVariable UUID userId,
                @AuthenticationPrincipal CurrentUser user) {
        service.removeCollaborator(owner, name, user, userId);
    }

    @GetMapping("/teams")
    List<Team> teams(@AuthenticationPrincipal CurrentUser user) { return service.teams(user); }

    @PostMapping("/teams")
    @ResponseStatus(HttpStatus.CREATED)
    UUID createTeam(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody NewTeam request) {
        return service.createTeam(user, request.name());
    }

    @PostMapping("/teams/{id}/members")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void member(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody Member request) {
        service.addMember(id, user, request.username());
    }

    @DeleteMapping("/teams/{id}/members/{username}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@PathVariable UUID id, @PathVariable String username, @AuthenticationPrincipal CurrentUser user) {
        service.removeMember(id, user, username);
    }

    @PutMapping("/teams/{id}/repositories")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void attach(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user, @Valid @RequestBody TeamRepo request) {
        service.attach(id, user, request);
    }

    @DeleteMapping("/teams/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteTeam(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) { service.deleteTeam(id, user); }
}
