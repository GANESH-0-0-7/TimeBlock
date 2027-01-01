package com.timeblock.analytics.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class AnalyticsDtos {
    private AnalyticsDtos() {}

    public record Activity(String userName, String repositoryName, String type, String summary, OffsetDateTime occurredAt) {}
    public record Contributions(int year, long total, Map<LocalDate, Long> days, Map<String, Long> totals, List<Activity> recent) {}
    public record Statistics(long commits, long pullRequests, long issues, long contributors, OffsetDateTime lastActivity) {}
    public record Count(String label, long value) {}
    public record Insights(Statistics statistics, List<Count> weeklyCommits, List<Count> contributors) {}
}
