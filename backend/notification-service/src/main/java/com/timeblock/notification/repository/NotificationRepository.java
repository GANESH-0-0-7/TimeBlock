package com.timeblock.notification.repository;

import com.timeblock.notification.dto.NotificationDtos.*;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {
    private final JdbcClient db;

    public NotificationRepository(JdbcClient db) { this.db = db; }

    public void insert(UUID user, String type, String title, String link) {
        db.sql("insert into notifications(id, user_id, type, title, link) values (?,?,?,?,?)")
                .params(UUID.randomUUID(), user, type, title, link).update();
    }

    public Inbox inbox(UUID user) {
        var items = db.sql("select * from notifications where user_id = ? order by created_at desc limit 100").param(user)
                .query(Notification.class).list();
        long unread = db.sql("select count(*) from notifications where user_id = ? and not is_read").param(user)
                .query(Long.class).single();
        return new Inbox(items, unread);
    }

    public void markRead(UUID user, UUID id) {
        db.sql("update notifications set is_read = true where user_id = ? and id = ?").params(user, id).update();
    }

    public void markAllRead(UUID user) { db.sql("update notifications set is_read = true where user_id = ?").param(user).update(); }

    public Preferences preferences(UUID user) {
        return db.sql("select * from notification_preferences where user_id = ?").param(user).query(Preferences.class)
                .optional().orElse(new Preferences(true, true, true, false));
    }

    public void save(UUID user, Preferences p) {
        db.sql("""
                insert into notification_preferences values (?,?,?,?,?) on conflict (user_id) do update set
                pull_requests = excluded.pull_requests, issues = excluded.issues,
                repository_activity = excluded.repository_activity, email = excluded.email""")
                .params(List.of(user, p.pullRequests(), p.issues(), p.repositoryActivity(), p.email())).update();
    }
}
