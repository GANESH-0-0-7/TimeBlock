package com.timeblock.repository.repository;

import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.dto.Permission;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Composite-key link tables (permissions, stars, watchers, forks, branch rules). */
@Repository
public class RepoRelations {
    public record Grant(UUID userId, String role, String source) {}

    private final JdbcTemplate jdbc;

    public RepoRelations(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Permission permission(UUID repo, UUID user) {
        return jdbc.queryForList("select role from repository_permissions where repository_id = ? and user_id = ?",
                        String.class, repo, user).stream().map(Permission::valueOf)
                .max(Enum::compareTo).orElse(Permission.NONE);
    }

    public void grant(UUID repo, UUID user, Permission role, String source) {
        jdbc.update("""
                insert into repository_permissions(repository_id, user_id, role, source) values (?,?,?,?)
                on conflict (repository_id, user_id, source) do update set role = excluded.role""",
                repo, user, role.name(), source);
    }

    public void revoke(UUID repo, UUID user, String source) {
        jdbc.update("delete from repository_permissions where repository_id = ? and user_id = ? and source = ?", repo, user, source);
    }

    public List<Grant> grants(UUID repo) {
        return jdbc.query("select user_id, role, source from repository_permissions where repository_id = ?",
                (rs, i) -> new Grant(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)), repo);
    }

    /** table must be one of the fixed names used by the service, never user input. */
    public boolean add(String table, UUID repo, UUID user) {
        return jdbc.update("insert into " + table + "(repository_id, user_id) values (?,?) on conflict do nothing", repo, user) == 1;
    }

    public void remove(String table, UUID repo, UUID user) {
        jdbc.update("delete from " + table + " where repository_id = ? and user_id = ?", repo, user);
    }

    public boolean has(String table, UUID repo, UUID user) {
        return user != null && Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from " + table + " where repository_id = ? and user_id = ?)", Boolean.class, repo, user));
    }

    public long count(String table, UUID repo) {
        return jdbc.queryForObject("select count(*) from " + table + " where repository_id = ?", Long.class, repo);
    }

    public List<UUID> watchers(UUID repo) {
        return jdbc.queryForList("select user_id from repository_watchers where repository_id = ?", UUID.class, repo);
    }

    public void recordFork(UUID fork, UUID source, UUID user) {
        jdbc.update("insert into repository_forks(fork_id, source_id, user_id) values (?,?,?)", fork, source, user);
    }

    public long forkCount(UUID source) {
        return jdbc.queryForObject("select count(*) from repository_forks where source_id = ?", Long.class, source);
    }

    public List<BranchRule> rules(UUID repo) {
        return jdbc.query("select * from branch_protections where repository_id = ? order by pattern",
                (rs, i) -> new BranchRule(rs.getString("pattern"), rs.getBoolean("require_pull_request"),
                        rs.getInt("required_approvals"), rs.getBoolean("allow_force_push")), repo);
    }

    public void saveRule(UUID repo, BranchRule r) {
        jdbc.update("""
                insert into branch_protections values (?,?,?,?,?) on conflict (repository_id, pattern) do update
                set require_pull_request = excluded.require_pull_request, required_approvals = excluded.required_approvals,
                    allow_force_push = excluded.allow_force_push""",
                repo, r.pattern(), r.requirePullRequest(), r.requiredApprovals(), r.allowForcePush());
    }

    public void deleteRule(UUID repo, String pattern) {
        jdbc.update("delete from branch_protections where repository_id = ? and pattern = ?", repo, pattern);
    }
}
