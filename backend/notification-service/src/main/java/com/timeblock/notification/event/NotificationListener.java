package com.timeblock.notification.event;

import com.timeblock.common.client.AuthClient;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.EventInbox;
import com.timeblock.common.event.Queues;
import com.timeblock.notification.repository.NotificationRepository;
import com.timeblock.notification.service.LiveStream;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Configuration(proxyBeanMethods = false)
public class NotificationListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);
    private final EventInbox inbox;
    private final NotificationRepository notifications;
    private final RepositoryClient repositories;
    private final AuthClient auth;
    private final LiveStream stream;
    private final ObjectProvider<JavaMailSender> mail;
    private final String mailHost;
    private final String mailFrom;

    public NotificationListener(EventInbox inbox, NotificationRepository notifications, RepositoryClient repositories,
                                AuthClient auth, LiveStream stream, ObjectProvider<JavaMailSender> mail,
                                @Value("${spring.mail.host:}") String mailHost,
                                @Value("${timeblock.notification.mail-from}") String mailFrom) {
        this.inbox = inbox;
        this.notifications = notifications;
        this.repositories = repositories;
        this.auth = auth;
        this.stream = stream;
        this.mail = mail;
        this.mailHost = mailHost;
        this.mailFrom = mailFrom;
    }

    @Bean
    static Declarables notificationQueue() {
        return Queues.consumer("timeblock.notification", "CommitReceived", "PullRequestCreated", "PullRequestMerged",
                "PullRequestReviewed", "PullRequestCommented", "IssueCreated", "IssueClosed", "IssueReopened",
                "IssueAssigned", "IssueCommented", "RepositoryStarred");
    }

    static String title(DomainEvent e) {
        String repo = e.text("repository");
        String ref = " " + repo + "#" + e.text("number") + ": " + e.text("title");
        return e.actorName() + switch (e.type()) {
            case "CommitReceived" -> " pushed to " + e.text("branch") + " in " + repo;
            case "RepositoryStarred" -> " starred " + repo;
            case "PullRequestCreated" -> " opened pull request" + ref;
            case "PullRequestMerged" -> " merged" + ref;
            case "PullRequestReviewed" -> " reviewed" + ref;
            case "IssueCreated" -> " opened issue" + ref;
            case "IssueClosed" -> " closed" + ref;
            case "IssueReopened" -> " reopened" + ref;
            case "IssueAssigned" -> " updated assignees on" + ref;
            default -> " commented on" + ref;
        };
    }

    static String link(DomainEvent e) {
        String base = "/" + e.text("repository");
        if (e.type().startsWith("PullRequest")) return base + "/pulls/" + e.text("number");
        if (e.type().startsWith("Issue")) return base + "/issues/" + e.text("number");
        return "CommitReceived".equals(e.type()) ? base + "/commits" : base;
    }

    @RabbitListener(queues = "timeblock.notification")
    @Transactional
    public void on(DomainEvent event) {
        if (!inbox.firstDelivery(event)) return;
        UUID repo = event.uuid("repositoryId");
        var recipients = new LinkedHashSet<UUID>("CommitReceived".equals(event.type())
                ? repositories.watchers(repo) : event.uuids("recipients"));
        recipients.remove(event.actorId());
        for (UUID user : recipients) {
            var prefs = notifications.preferences(user);
            boolean wanted = event.type().startsWith("PullRequest") ? prefs.pullRequests()
                    : event.type().startsWith("Issue") ? prefs.issues() : prefs.repositoryActivity();
            if (!wanted || !canSee(repo, user)) continue;
            notifications.insert(user, event.type(), title(event), link(event));
            boolean email = prefs.email();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    stream.publish(user, java.util.Map.of("title", title(event), "link", link(event)));
                    if (email) email(user, title(event));
                }
            });
        }
    }

    private boolean canSee(UUID repo, UUID user) {
        try {
            return repositories.byId(repo, user).permission() != Permission.NONE;
        } catch (feign.FeignException.NotFound e) {
            return false;
        }
    }

    private void email(UUID user, String text) {
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null || mailHost.isBlank()) return;
        try {
            for (var account : auth.byIds(List.of(user))) {
                var message = new SimpleMailMessage();
                message.setFrom(mailFrom);
                message.setTo(account.email());
                message.setSubject("TimeBlock: " + text);
                message.setText(text);
                sender.send(message);
            }
        } catch (Exception e) {
            log.warn("Notification email failed: {}", e.getMessage());
        }
    }
}
