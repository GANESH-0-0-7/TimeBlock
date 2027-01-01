package com.timeblock.collaboration.client;

import com.timeblock.collaboration.dto.CollabDtos.Comparison;
import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "git-hosting-service", contextId = "gitMergeClient")
public interface GitMergeClient {
    @GetMapping("/internal/git/repositories/{key}/compare")
    Comparison compare(@PathVariable("key") String key, @RequestParam("base") String base, @RequestParam("head") String head);

    @PostMapping("/internal/git/repositories/{key}/merge")
    Map<String, String> merge(@PathVariable("key") String key, @RequestBody Map<String, Object> request);
}
