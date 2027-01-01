package com.timeblock.analytics.client;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "git-hosting-service", contextId = "historyClient")
public interface HistoryClient {
    @GetMapping("/internal/git/repositories/{key}/history")
    List<JsonNode> history(@PathVariable("key") String key);
}
