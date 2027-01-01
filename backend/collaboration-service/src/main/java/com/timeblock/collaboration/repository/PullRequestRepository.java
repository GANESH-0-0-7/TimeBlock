package com.timeblock.collaboration.repository;

import com.timeblock.collaboration.dto.CollabDtos.*;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PullRequestRepository {
    private final JdbcClient db;

    public PullRequestRepository(JdbcClient db) { this.db = db; }

    public List<PullRequest> list(UUID repo, String status) {
        return db.sql("select * from pull_requests where repository_id = ? and (? = '' or status = ?) order by number desc limit 200")
                .params(repo, status, status).query(PullRequest.class).list();
    }

    public List<PullRequest> openByAuthor(UUID author) {
        return db.sql("select * from pull_requests where author_id = ? and status = 'OPEN' order by updated_at desc limit 50")
                .param(author).query(PullRequest.class).list();
    }

    public PullRequest find(UUID repo, int number, boolean lock) {
        return db.sql("select * from pull_requests where repository_id = ? and number = ?" + (lock ? " for update" : ""))
                .params(repo, number).query(PullRequest.class).optional()
                .orElseThrow(() -> ApiException.notFound("Pull request not found"));
    }

    public boolean openExists(UUID repo, String base, String head) {
        return db.sql("select exists(select 1 from pull_requests where repository_id=? and base_branch=? and head_branch=? and status='OPEN')")
                .params(repo, base, head).query(Boolean.class).single();
    }

    public PullRequest insert(RepoAccess repo, CurrentUser user, OpenPull r) {
        db.sql("select pg_advisory_xact_lock(hashtext(?))").param(repo.id().toString()).query().listOfRows();
        int number = db.sql("select coalesce(max(number), 0) + 1 from pull_requests where repository_id = ?")
                .param(repo.id()).query(Integer.class).single();
        db.sql("""
                insert into pull_requests(id, repository_id, repository_name, number, title, description, author_id, author_name,
                base_branch, head_branch) values (?,?,?,?,?,?,?,?,?,?)""")
                .params(UUID.randomUUID(), repo.id(), repo.fullName(), number, r.title(), r.description(), user.id(),
                        user.username(), r.base(), r.head()).update();
        return find(repo.id(), number, false);
    }

    public void setStatus(UUID id, String status) {
        db.sql("update pull_requests set status = ?, updated_at = now() where id = ?").params(status, id).update();
    }

    public void markMerged(UUID id, String sha, String by) {
        db.sql("update pull_requests set status='MERGED', merge_sha=?, merged_by=?, updated_at=now() where id=?")
                .params(sha, by, id).update();
    }

    public List<Review> reviews(UUID pull) {
        return db.sql("select * from pull_request_reviews where pull_request_id = ? order by created_at").param(pull)
                .query(Review.class).list();
    }

    public void insertReview(UUID pull, CurrentUser user, NewReview r, boolean authoritative) {
        db.sql("insert into pull_request_reviews(id, pull_request_id, reviewer_id, reviewer_name, state, body, commit_sha, authoritative) values (?,?,?,?,?,?,?,?)")
                .params(UUID.randomUUID(), pull, user.id(), user.username(), r.state(), r.body(), r.commitSha(), authoritative).update();
    }

    public List<Comment> comments(UUID pull) {
        return db.sql("select * from pull_request_comments where pull_request_id = ? order by created_at").param(pull)
                .query(Comment.class).list();
    }

    public void insertComment(UUID pull, CurrentUser user, NewComment c) {
        db.sql("insert into pull_request_comments(id, pull_request_id, author_id, author_name, path, line, body) values (?,?,?,?,?,?,?)")
                .params(UUID.randomUUID(), pull, user.id(), user.username(), c.path(), c.line(), c.body()).update();
    }
}
