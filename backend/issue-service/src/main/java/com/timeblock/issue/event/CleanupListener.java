package com.timeblock.issue.event;

import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.EventInbox;
import com.timeblock.common.event.Queues;
import com.timeblock.issue.repository.IssueRepository;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.Transactional;

@Configuration(proxyBeanMethods = false)
public class CleanupListener {
    private final EventInbox inbox;
    private final IssueRepository issues;

    public CleanupListener(EventInbox inbox, IssueRepository issues) {
        this.inbox = inbox;
        this.issues = issues;
    }

    @Bean
    static Declarables issueQueue() { return Queues.consumer("timeblock.issue", "RepositoryDeleted"); }

    @RabbitListener(queues = "timeblock.issue")
    @Transactional
    public void on(DomainEvent event) {
        if (inbox.firstDelivery(event)) issues.deleteRepository(event.uuid("repositoryId"));
    }
}
