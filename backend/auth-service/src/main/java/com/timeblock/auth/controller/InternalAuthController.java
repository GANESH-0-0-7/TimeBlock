package com.timeblock.auth.controller;

import com.timeblock.auth.entity.User;
import com.timeblock.auth.repository.UserRepository;
import com.timeblock.auth.service.AccessTokenService;
import com.timeblock.common.client.AuthClient.Account;
import com.timeblock.common.client.AuthClient.TokenCheck;
import com.timeblock.common.client.AuthClient.TokenIdentity;
import com.timeblock.common.exception.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal")
public class InternalAuthController {
    private final AccessTokenService tokens;
    private final UserRepository users;

    public InternalAuthController(AccessTokenService tokens, UserRepository users) {
        this.tokens = tokens;
        this.users = users;
    }

    @PostMapping("/tokens/verify")
    TokenIdentity verify(@RequestBody TokenCheck check) { return tokens.verify(check.username(), check.token()); }

    @GetMapping("/users/by-username/{username}")
    Account byUsername(@PathVariable String username) {
        return users.findByUsernameIgnoreCase(username).map(InternalAuthController::view)
                .orElseThrow(() -> ApiException.notFound("User not found"));
    }

    @GetMapping("/users")
    List<Account> byIds(@RequestParam List<UUID> ids) {
        return users.findAllById(ids).stream().map(InternalAuthController::view).toList();
    }

    @GetMapping("/users/by-email")
    List<Account> byEmails(@RequestParam List<String> emails) {
        return users.findByEmails(emails.stream().map(String::toLowerCase).toList()).stream()
                .map(InternalAuthController::view).toList();
    }

    private static Account view(User u) { return new Account(u.getId(), u.getUsername(), u.getEmail()); }
}
