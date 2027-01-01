package com.timeblock.collaboration.service;

import com.timeblock.collaboration.dto.CollabDtos.*;
import com.timeblock.common.client.AuthClient;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CommunityService {
    private record TeamRow(UUID id, String name, UUID ownerId) {}
    private record MemberRow(UUID userId, String username) {}
    private record RepoGrant(UUID repositoryId, String role) {}

    private final JdbcClient db;
    private final RepoGuard guard;
    private final RepositoryClient repositories;
    private final AuthClient auth;

    public CommunityService(JdbcClient db, RepoGuard guard, RepositoryClient repositories, AuthClient auth) {
        this.db = db;
        this.guard = guard;
        this.repositories = repositories;
        this.auth = auth;
    }

    public List<Discussion> discussions(String owner, String name, CurrentUser user) {
        return db.sql("select * from discussions where repository_id = ? order by created_at desc limit 200")
                .param(guard.require(owner, name, user, Permission.READ).id()).query(Discussion.class).list();
    }

    public UUID start(String owner, String name, CurrentUser user, NewDiscussion d) {
        var repo = guard.require(owner, name, user, Permission.READ);
        UUID id = UUID.randomUUID();
        db.sql("insert into discussions(id, repository_id, title, body, author_id, author_name) values (?,?,?,?,?,?)")
                .params(id, repo.id(), d.title(), d.body(), user.id(), user.username()).update();
        return id;
    }

    private Discussion find(String owner, String name, UUID id, CurrentUser user) {
        return db.sql("select * from discussions where id = ? and repository_id = ?")
                .params(id, guard.require(owner, name, user, Permission.READ).id()).query(Discussion.class).optional()
                .orElseThrow(() -> ApiException.notFound("Discussion not found"));
    }

    public DiscussionDetail discussion(String owner, String name, UUID id, CurrentUser user) {
        Discussion d = find(owner, name, id, user);
        var comments = db.sql("select id, author_id, author_name, null as path, null::int as line, body, created_at from discussion_comments where discussion_id = ? order by created_at")
                .param(id).query(Comment.class).list();
        return new DiscussionDetail(d, comments);
    }

    public void reply(String owner, String name, UUID id, CurrentUser user, String body) {
        find(owner, name, id, user);
        db.sql("insert into discussion_comments(id, discussion_id, author_id, author_name, body) values (?,?,?,?,?)")
                .params(UUID.randomUUID(), id, user.id(), user.username(), body).update();
    }

    public List<Collaborator> collaborators(String owner, String name, CurrentUser user) {
        var repo = guard.require(owner, name, user, Permission.WRITE);
        return db.sql("select user_id, username, role from repository_collaborators where repository_id = ? order by username")
                .param(repo.id()).query(Collaborator.class).list();
    }

    public void addCollaborator(String owner, String name, CurrentUser user, AddCollaborator request) {
        var repo = guard.require(owner, name, user, Permission.ADMIN);
        var account = auth.byUsername(request.username());
        if (account.id().equals(repo.ownerId())) throw ApiException.badRequest("The owner already has full access");
        db.sql("""
                insert into repository_collaborators(repository_id, user_id, username, role) values (?,?,?,?)
                on conflict (repository_id, user_id) do update set role = excluded.role""")
                .params(repo.id(), account.id(), account.username(), request.role()).update();
        repositories.grant(repo.id(), account.id(), Permission.valueOf(request.role()), "direct");
    }

    public void removeCollaborator(String owner, String name, CurrentUser user, UUID userId) {
        var repo = guard.require(owner, name, user, Permission.ADMIN);
        db.sql("delete from repository_collaborators where repository_id = ? and user_id = ?").params(repo.id(), userId).update();
        repositories.revoke(repo.id(), userId, "direct");
    }

    // ---------- teams ----------

    private static String source(UUID team) { return "team:" + team; }

    private TeamRow owned(UUID id, CurrentUser user) {
        return db.sql("select id, name, owner_id from teams where id = ? and owner_id = ?").params(id, user.id())
                .query(TeamRow.class).optional().orElseThrow(() -> ApiException.notFound("Team not found"));
    }

    private List<MemberRow> members(UUID team) {
        return db.sql("select user_id, username from team_members where team_id = ? order by username").param(team)
                .query(MemberRow.class).list();
    }

    private List<RepoGrant> grants(UUID team) {
        return db.sql("select repository_id, role from team_repositories where team_id = ?").param(team)
                .query(RepoGrant.class).list();
    }

    public List<Team> teams(CurrentUser user) {
        return db.sql("""
                select id, name, owner_id from teams t where owner_id = ?
                or exists (select 1 from team_members m where m.team_id = t.id and m.user_id = ?) order by name""")
                .params(user.id(), user.id()).query(TeamRow.class).list().stream()
                .map(t -> new Team(t.id(), t.name(), t.ownerId(), members(t.id()).stream().map(MemberRow::username).toList(),
                        db.sql("select repository_name from team_repositories where team_id = ?").param(t.id())
                                .query(String.class).list()))
                .toList();
    }

    public UUID createTeam(CurrentUser user, String name) {
        UUID id = UUID.randomUUID();
        db.sql("insert into teams(id, name, owner_id) values (?,?,?)").params(id, name, user.id()).update();
        return id;
    }

    public void addMember(UUID id, CurrentUser user, String username) {
        owned(id, user);
        var account = auth.byUsername(username);
        db.sql("insert into team_members(team_id, user_id, username) values (?,?,?) on conflict do nothing")
                .params(id, account.id(), account.username()).update();
        grants(id).forEach(g -> repositories.grant(g.repositoryId(), account.id(), Permission.valueOf(g.role()), source(id)));
    }

    public void removeMember(UUID id, CurrentUser user, String username) {
        owned(id, user);
        members(id).stream().filter(m -> m.username().equalsIgnoreCase(username)).forEach(m -> {
            grants(id).forEach(g -> repositories.revoke(g.repositoryId(), m.userId(), source(id)));
            db.sql("delete from team_members where team_id = ? and user_id = ?").params(id, m.userId()).update();
        });
    }

    public void attach(UUID id, CurrentUser user, TeamRepo request) {
        owned(id, user);
        var repo = guard.require(request.owner(), request.name(), user, Permission.ADMIN);
        db.sql("""
                insert into team_repositories(team_id, repository_id, repository_name, role) values (?,?,?,?)
                on conflict (team_id, repository_id) do update set role = excluded.role""")
                .params(id, repo.id(), repo.fullName(), request.role()).update();
        members(id).forEach(m -> repositories.grant(repo.id(), m.userId(), Permission.valueOf(request.role()), source(id)));
    }

    public void deleteTeam(UUID id, CurrentUser user) {
        owned(id, user);
        for (RepoGrant g : grants(id)) members(id).forEach(m -> repositories.revoke(g.repositoryId(), m.userId(), source(id)));
        db.sql("delete from teams where id = ?").param(id).update();
    }
}
