package com.timeblock.analytics.service;

import com.timeblock.analytics.client.HistoryClient;
import com.timeblock.analytics.dto.AnalyticsDtos.*;
import com.timeblock.common.client.AuthClient;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AnalyticsService {
    private record Row(UUID repositoryId, String userName, String repositoryName, String type, String summary,
                       OffsetDateTime occurredAt) {}

    private final JdbcClient db;
    private final RepositoryClient repositories;
    private final HistoryClient history;
    private final AuthClient auth;

    public AnalyticsService(JdbcClient db, RepositoryClient repositories, HistoryClient history, AuthClient auth) {
        this.db = db;
        this.repositories = repositories;
        this.history = history;
        this.auth = auth;
    }

    public void record(UUID userId, String userName, UUID repo, String repoName, String type, String key, String summary,
                       OffsetDateTime at) {
        db.sql("""
                insert into contribution_events(user_id, user_name, repository_id, repository_name, type, dedupe_key, summary, occurred_at)
                values (?,?,?,?,?,?,?,?) on conflict (dedupe_key) do nothing""")
                .params(java.util.Arrays.asList(userId, userName, repo, repoName, type, key, summary, at)).update();
    }

    public void refresh(UUID repo) {
        db.sql("""
                insert into repository_statistics
                select repository_id, count(*) filter (where type = 'COMMIT'), count(*) filter (where type = 'PULL_REQUEST'),
                       count(*) filter (where type = 'ISSUE'), count(distinct user_id), max(occurred_at)
                from contribution_events where repository_id = ? group by repository_id
                on conflict (repository_id) do update set commits = excluded.commits, pull_requests = excluded.pull_requests,
                    issues = excluded.issues, contributors = excluded.contributors, last_activity = excluded.last_activity""")
                .param(repo).update();
    }

    public void forget(UUID repo) {
        db.sql("delete from contribution_events where repository_id = ?").param(repo).update();
        db.sql("delete from repository_statistics where repository_id = ?").param(repo).update();
    }

    /** Only activity in repositories the viewer can currently read is counted. */
    @Transactional(readOnly = true)
    public Contributions contributions(String username, int year, CurrentUser viewer) {
        var from = OffsetDateTime.of(year, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        var rows = db.sql("""
                select repository_id, user_name, repository_name, type, summary, occurred_at from contribution_events
                where lower(user_name) = lower(?) and occurred_at >= ? and occurred_at < ? order by occurred_at desc""")
                .params(username, from, from.plusYears(1)).query(Row.class).list();
        var visible = new java.util.HashMap<UUID, Boolean>();
        var days = new LinkedHashMap<LocalDate, Long>();
        var totals = new LinkedHashMap<String, Long>();
        var recent = new java.util.ArrayList<Activity>();
        long total = 0;
        for (Row row : rows) {
            if (!visible.computeIfAbsent(row.repositoryId(), id -> canRead(id, viewer))) continue;
            total++;
            days.merge(row.occurredAt().withOffsetSameInstant(ZoneOffset.UTC).toLocalDate(), 1L, Long::sum);
            totals.merge(row.type(), 1L, Long::sum);
            if (recent.size() < 20) {
                recent.add(new Activity(row.userName(), row.repositoryName(), row.type(), row.summary(), row.occurredAt()));
            }
        }
        return new Contributions(year, total, days, totals, recent);
    }

    private boolean canRead(UUID repo, CurrentUser viewer) {
        try {
            return repositories.byId(repo, CurrentUser.idOf(viewer)).permission() != Permission.NONE;
        } catch (feign.FeignException.NotFound e) {
            return false;
        }
    }

    private RepoAccess require(String owner, String name, CurrentUser user, Permission needed) {
        var access = repositories.byName(owner, name, CurrentUser.idOf(user));
        if (access.permission() == Permission.NONE) throw ApiException.notFound("Repository not found");
        if (!access.permission().atLeast(needed)) throw ApiException.forbidden("Insufficient permission");
        return access;
    }

    @Transactional(readOnly = true)
    public Insights insights(String owner, String name, CurrentUser user) {
        UUID id = require(owner, name, user, Permission.READ).id();
        var stats = db.sql("select commits, pull_requests, issues, contributors, last_activity from repository_statistics where repository_id = ?")
                .param(id).query(Statistics.class).optional().orElse(new Statistics(0, 0, 0, 0, null));
        var weekly = db.sql("""
                select to_char(date_trunc('week', occurred_at), 'YYYY-MM-DD') as label, count(*) as value from contribution_events
                where repository_id = ? and type = 'COMMIT' and occurred_at > now() - interval '26 weeks' group by 1 order by 1""")
                .param(id).query(Count.class).list();
        var contributors = db.sql("""
                select coalesce(user_name, 'unknown') as label, count(*) as value from contribution_events
                where repository_id = ? and type = 'COMMIT' group by 1 order by 2 desc limit 10""")
                .param(id).query(Count.class).list();
        return new Insights(stats, weekly, contributors);
    }

    /** Rebuilds the commit index from the Git repository, which is the source of truth. */
    public int reindex(String owner, String name, CurrentUser user) {
        var repo = require(owner, name, user, Permission.ADMIN);
        var commits = history.history(repo.storageKey());
        var emails = commits.stream().map(c -> c.path("authorEmail").asText().toLowerCase()).distinct().limit(100).toList();
        Map<String, AuthClient.Account> accounts = new java.util.HashMap<>();
        if (!emails.isEmpty()) auth.byEmails(emails).forEach(a -> accounts.put(a.email().toLowerCase(), a));
        db.sql("delete from contribution_events where repository_id = ? and type = 'COMMIT'").param(repo.id()).update();
        for (var c : commits) {
            var account = accounts.get(c.path("authorEmail").asText().toLowerCase());
            String message = c.path("message").asText().lines().findFirst().orElse("");
            record(account == null ? null : account.id(), account == null ? null : account.username(), repo.id(), repo.fullName(),
                    "COMMIT", "commit:" + repo.id() + ":" + c.path("sha").asText(),
                    message.length() > 200 ? message.substring(0, 200) : message, OffsetDateTime.parse(c.path("date").asText()));
        }
        refresh(repo.id());
        return commits.size();
    }
}
