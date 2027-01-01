package com.timeblock.common.client;

import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import java.util.List;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "repository-service", contextId = "repositoryClient")
public interface RepositoryClient {
    @GetMapping("/internal/repositories/by-name/{owner}/{name}")
    RepoAccess byName(@PathVariable("owner") String owner, @PathVariable("name") String name,
                      @RequestParam(value = "userId", required = false) UUID userId);

    @GetMapping("/internal/repositories/{id}")
    RepoAccess byId(@PathVariable("id") UUID id, @RequestParam(value = "userId", required = false) UUID userId);

    @GetMapping("/internal/repositories/{id}/watchers")
    List<UUID> watchers(@PathVariable("id") UUID id);

    @PutMapping("/internal/repositories/{id}/permissions/{userId}")
    void grant(@PathVariable("id") UUID id, @PathVariable("userId") UUID userId,
               @RequestParam("role") Permission role, @RequestParam("source") String source);

    @DeleteMapping("/internal/repositories/{id}/permissions/{userId}")
    void revoke(@PathVariable("id") UUID id, @PathVariable("userId") UUID userId, @RequestParam("source") String source);
}
