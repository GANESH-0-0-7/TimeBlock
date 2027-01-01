package com.timeblock.analytics.controller;

import com.timeblock.analytics.dto.AnalyticsDtos.*;
import com.timeblock.analytics.service.AnalyticsService;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import java.time.Year;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private final AnalyticsService service;

    public AnalyticsController(AnalyticsService service) { this.service = service; }

    @GetMapping("/users/{username}/contributions")
    Contributions contributions(@PathVariable String username, @RequestParam(required = false) Integer year,
                                @AuthenticationPrincipal CurrentUser viewer) {
        int y = year == null ? Year.now().getValue() : year;
        if (y < 1970 || y > 2200) throw ApiException.badRequest("Invalid year");
        return service.contributions(username, y, viewer);
    }

    @GetMapping("/repositories/{owner}/{name}")
    Insights insights(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        return service.insights(owner, name, user);
    }

    @PostMapping("/repositories/{owner}/{name}/reindex")
    Map<String, Integer> reindex(@PathVariable String owner, @PathVariable String name, @AuthenticationPrincipal CurrentUser user) {
        return Map.of("commits", service.reindex(owner, name, user));
    }
}
