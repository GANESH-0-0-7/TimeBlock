package com.timeblock.common.client;

import java.util.List;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "auth-service", contextId = "authClient")
public interface AuthClient {
    record Account(UUID id, String username, String email) {}
    record TokenCheck(String username, String token) {}
    record TokenIdentity(UUID userId, String username, List<String> scopes) {}

    @PostMapping("/internal/tokens/verify")
    TokenIdentity verifyToken(@RequestBody TokenCheck check);

    @GetMapping("/internal/users/by-username/{username}")
    Account byUsername(@PathVariable("username") String username);

    @GetMapping("/internal/users")
    List<Account> byIds(@RequestParam("ids") List<UUID> ids);

    @GetMapping("/internal/users/by-email")
    List<Account> byEmails(@RequestParam("emails") List<String> emails);
}
