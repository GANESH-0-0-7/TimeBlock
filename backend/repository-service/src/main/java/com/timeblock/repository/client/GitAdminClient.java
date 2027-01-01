package com.timeblock.repository.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "git-hosting-service", contextId = "gitAdminClient")
public interface GitAdminClient {
    record Init(UUID storageKey, String defaultBranch, String readme, String authorName) {}

    @PostMapping("/internal/git/repositories")
    void init(@RequestBody Init request);

    @PostMapping("/internal/git/repositories/{key}/fork/{newKey}")
    void fork(@PathVariable("key") UUID key, @PathVariable("newKey") UUID newKey);

    @PutMapping("/internal/git/repositories/{key}/head")
    void setDefaultBranch(@PathVariable("key") UUID key, @RequestParam("branch") String branch);

    @DeleteMapping("/internal/git/repositories/{key}")
    void delete(@PathVariable("key") UUID key);
}
