package com.timeblock.user.controller;

import com.timeblock.common.security.CurrentUser;
import com.timeblock.user.dto.UserDtos;
import com.timeblock.user.service.ProfileService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final ProfileService service;

    public UserController(ProfileService service) { this.service = service; }

    @GetMapping
    UserDtos.Page search(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page) {
        return service.search(q, page);
    }

    @PutMapping("/me")
    UserDtos.Profile update(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody UserDtos.UpdateProfile request) {
        return service.update(user, request);
    }

    @PutMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void avatar(@AuthenticationPrincipal CurrentUser user, @RequestPart("file") MultipartFile file) {
        service.setAvatar(user, file);
    }

    @GetMapping("/{username}")
    UserDtos.ProfileView view(@PathVariable String username, @AuthenticationPrincipal CurrentUser viewer) {
        return service.view(username, viewer);
    }

    @GetMapping("/{username}/avatar")
    ResponseEntity<byte[]> getAvatar(@PathVariable String username) {
        var a = service.avatar(username);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.type())).body(a.data());
    }

    @PutMapping("/{username}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void follow(@AuthenticationPrincipal CurrentUser user, @PathVariable String username) { service.follow(user, username, true); }

    @DeleteMapping("/{username}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unfollow(@AuthenticationPrincipal CurrentUser user, @PathVariable String username) { service.follow(user, username, false); }

    @GetMapping("/{username}/followers")
    List<String> followers(@PathVariable String username) { return service.followers(username); }

    @GetMapping("/{username}/following")
    List<String> following(@PathVariable String username) { return service.following(username); }
}
