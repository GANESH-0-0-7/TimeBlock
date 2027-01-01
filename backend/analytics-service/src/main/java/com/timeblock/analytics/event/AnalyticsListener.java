package com.timeblock.analytics.event;

import com.timeblock.analytics.service.AnalyticsService;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.EventInbox;
import com.timeblock.common.event.Queues;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.Transactional;

@Configuration(proxyBeanMethods = false)
public class AnalyticsListener {
    private final EventInbox inbox;
    private final AnalyticsService analytics;

    public AnalyticsListener(EventInbox inbox, AnalyticsService analytics) {
        this.inbox = inbox;
        this.analytics = analytics;
    }

    @Bean
    static Declarables analyticsQueue() {
        return Queues.consumer("timeblock.analytics", "CommitReceived", "RepositoryCreated", "RepositoryDeleted",
                "PullRequestCreated", "PullRequestMerged", "IssueCreated", "IssueClosed");
    }

    @RabbitListener(queues = "timeblock.analytics")
    @Transactional
    public void on(DomainEvent event) {
        if (!inbox.firstDelivery(event)) return;
        UUID repo = event.uuid("repositoryId");
        String name = event.text("repository");
        OffsetDateTime at = event.occurredAt().atOffset(ZoneOffset.UTC);
        if ("RepositoryDeleted".equals(event.type())) {
            analytics.forget(repo);
            return;
        }
        if ("CommitReceived".equals(event.type())) {
            // Commits are credited to the account that first pushed them.
            for (Object item : (List<?>) event.data().get("commits")) {
                Map<?, ?> c = (Map<?, ?>) item;
                analytics.record(event.actorId(), event.actorName(), repo, name, "COMMIT", "commit:" + repo + ":" + c.get("sha"),
                        String.valueOf(c.get("message")), OffsetDateTime.parse(String.valueOf(c.get("date"))));
            }
        } else {
            String type = switch (event.type()) {
                case "RepositoryCreated" -> "REPOSITORY";
                case "PullRequestCreated" -> "PULL_REQUEST";
                case "PullRequestMerged" -> "MERGE";
                case "IssueCreated" -> "ISSUE";
                default -> "ISSUE_CLOSED";
            };
            analytics.record(event.actorId(), event.actorName(), repo, name, type, event.eventId().toString(),
                    event.data().get("title") == null ? name : event.text("title"), at);
        }
        analytics.refresh(repo);
    }
}
