package com.timeblock.collaboration.event;

import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.EventInbox;
import com.timeblock.common.event.Queues;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@Configuration(proxyBeanMethods = false)
public class CleanupListener {
    private final EventInbox inbox;
    private final JdbcClient db;

    public CleanupListener(EventInbox inbox, JdbcClient db) {
        this.inbox = inbox;
        this.db = db;
    }

    @Bean
    static Declarables collaborationQueue() { return Queues.consumer("timeblock.collaboration", "RepositoryDeleted"); }

    @RabbitListener(queues = "timeblock.collaboration")
    @Transactional
    public void on(DomainEvent event) {
        if (!inbox.firstDelivery(event)) return;
        for (String table : new String[] {"pull_requests", "discussions", "repository_collaborators", "team_repositories"}) {
            db.sql("delete from " + table + " where repository_id = ?").param(event.uuid("repositoryId")).update();
        }
    }
}
