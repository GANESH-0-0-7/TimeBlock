package com.timeblock.issue.repository;

import com.timeblock.common.client.AuthClient.Account;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.issue.dto.IssueDtos.*;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class IssueRepository {
    private final JdbcClient db;

    public IssueRepository(JdbcClient db) { this.db = db; }

    public List<Issue> list(UUID repo, String status, String label, String q) {
        return db.sql("""
                select * from issues i where repository_id = ? and (? = '' or status = ?)
                and (? = '' or exists (select 1 from issue_labels l where l.issue_id = i.id and l.label = ?))
                and (? = '' or position(lower(?) in lower(title)) > 0) order by number desc limit 200""")
                .params(repo, status, status, label, label, q, q).query(Row.class).list().stream().map(this::hydrate).toList();
    }

    public List<Issue> assignedTo(UUID user) {
        return db.sql("select i.* from issues i join issue_assignments a on a.issue_id = i.id where a.user_id = ? and i.status = 'OPEN' order by i.updated_at desc limit 50")
                .param(user).query(Row.class).list().stream().map(this::hydrate).toList();
    }

    public Issue hydrate(Row row) {
        return new Issue(row,
                db.sql("select label from issue_labels where issue_id = ? order by label").param(row.id()).query(String.class).list(),
                db.sql("select username from issue_assignments where issue_id = ? order by username").param(row.id()).query(String.class).list());
    }

    public Row find(UUID repo, int number) {
        return db.sql("select * from issues where repository_id = ? and number = ?").params(repo, number).query(Row.class)
                .optional().orElseThrow(() -> ApiException.notFound("Issue not found"));
    }

    public Row insert(RepoAccess repo, CurrentUser user, String title, String body, String priority) {
        db.sql("select pg_advisory_xact_lock(hashtext(?))").param(repo.id().toString()).query().listOfRows();
        int number = db.sql("select coalesce(max(number), 0) + 1 from issues where repository_id = ?").param(repo.id())
                .query(Integer.class).single();
        db.sql("insert into issues(id, repository_id, repository_name, number, title, body, author_id, author_name, priority) values (?,?,?,?,?,?,?,?,?)")
                .params(UUID.randomUUID(), repo.id(), repo.fullName(), number, title, body, user.id(), user.username(), priority).update();
        return find(repo.id(), number);
    }

    public void update(UUID id, String title, String body, String status, String priority) {
        db.sql("update issues set title=?, body=?, status=?, priority=?, updated_at=now() where id=?")
                .params(title, body, status, priority, id).update();
    }

    public void labels(UUID id, List<String> labels) {
        db.sql("delete from issue_labels where issue_id = ?").param(id).update();
        labels.stream().map(String::strip).distinct().forEach(l ->
                db.sql("insert into issue_labels(issue_id, label) values (?,?)").params(id, l).update());
    }

    public void assignees(UUID id, List<Account> accounts) {
        db.sql("delete from issue_assignments where issue_id = ?").param(id).update();
        accounts.forEach(a -> db.sql("insert into issue_assignments(issue_id, user_id, username) values (?,?,?) on conflict do nothing")
                .params(id, a.id(), a.username()).update());
    }

    public List<UUID> participants(UUID id) {
        return db.sql("select user_id from issue_assignments where issue_id = ? union select author_id from issue_comments where issue_id = ?")
                .params(id, id).query(UUID.class).list();
    }

    public List<Comment> comments(UUID id) {
        return db.sql("select id, author_name, body, created_at from issue_comments where issue_id = ? order by created_at")
                .param(id).query(Comment.class).list();
    }

    public void comment(UUID id, CurrentUser user, String body) {
        db.sql("insert into issue_comments(id, issue_id, author_id, author_name, body) values (?,?,?,?,?)")
                .params(UUID.randomUUID(), id, user.id(), user.username(), body).update();
    }

    public void delete(UUID id) { db.sql("delete from issues where id = ?").param(id).update(); }

    public void deleteRepository(UUID repo) { db.sql("delete from issues where repository_id = ?").param(repo).update(); }
}
