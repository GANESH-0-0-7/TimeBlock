package com.timeblock.git.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.git.mapper.CommitMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * This service has no database, so events are spooled to disk and relayed to RabbitMQ.
 * A broker outage never blocks or fails a push.
 */
@Component
public class GitEvents {
    private static final Logger log = LoggerFactory.getLogger(GitEvents.class);

    public record Context(UUID repositoryId, String repository, boolean isPrivate, UUID actorId, String actorName) {}

    private final Path spool;
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;

    public GitEvents(@Value("${timeblock.git.data-dir}") String dataDir, RabbitTemplate rabbit, ObjectMapper json)
            throws IOException {
        this.spool = Files.createDirectories(Path.of(dataDir, "outbox"));
        this.rabbit = rabbit;
        this.json = json;
    }

    /** Call after a branch has moved. Never throws: the Git write has already succeeded. */
    public void branchUpdated(Repository repo, Context context, String refName, ObjectId oldId, ObjectId newId) {
        try {
            Map<String, Object> base = new LinkedHashMap<>();
            base.put("repositoryId", context.repositoryId());
            base.put("repository", context.repository());
            base.put("private", context.isPrivate());
            base.put("branch", Repository.shortenRefName(refName));
            base.put("newSha", newId.name());
            spool(DomainEvent.of("BranchUpdated", context.actorId(), context.actorName(), base));
            if (newId.equals(ObjectId.zeroId()) || !refName.startsWith(Constants.R_HEADS)) return;
            var commits = newCommits(repo, refName, oldId, newId);
            if (commits.isEmpty()) return;
            var data = new LinkedHashMap<>(base);
            data.put("commits", commits);
            spool(DomainEvent.of("CommitReceived", context.actorId(), context.actorName(), data));
        } catch (Exception e) {
            log.error("Could not record events for {}", context.repository(), e);
        }
    }

    /** Commits reachable from the new tip that no other branch (or the old tip) already had. */
    private List<Object> newCommits(Repository repo, String refName, ObjectId oldId, ObjectId newId) throws IOException {
        var commits = new ArrayList<>();
        try (RevWalk walk = new RevWalk(repo)) {
            walk.markStart(walk.parseCommit(newId));
            if (!oldId.equals(ObjectId.zeroId()) && repo.getObjectDatabase().has(oldId)) {
                walk.markUninteresting(walk.parseCommit(oldId));
            }
            for (Ref ref : repo.getRefDatabase().getRefsByPrefix(Constants.R_HEADS)) {
                if (!ref.getName().equals(refName)) walk.markUninteresting(walk.parseCommit(ref.getObjectId()));
            }
            for (RevCommit c : walk) {
                if (commits.size() >= 500) break;
                var commit = CommitMapper.map(c);
                String subject = c.getShortMessage();
                commits.add(Map.of("sha", commit.sha(), "date", commit.date().toString(), "email", commit.authorEmail(),
                        "message", subject.length() > 200 ? subject.substring(0, 200) : subject));
            }
        }
        return commits;
    }

    private void spool(DomainEvent event) throws IOException {
        Path temp = spool.resolve(event.eventId() + ".tmp");
        Files.write(temp, json.writeValueAsBytes(event));
        Files.move(temp, spool.resolve(event.eventId() + ".json"), StandardCopyOption.ATOMIC_MOVE);
    }

    @Scheduled(fixedDelay = 1000)
    public void relay() {
        try (var files = Files.newDirectoryStream(spool, "*.json")) {
            for (Path file : files) {
                byte[] body = Files.readAllBytes(file);
                String type = json.readTree(new String(body, StandardCharsets.UTF_8)).path("type").asText();
                var message = MessageBuilder.withBody(body).setContentType("application/json")
                        .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
                rabbit.invoke(channel -> {
                    channel.send(DomainEvent.EXCHANGE, type, message);
                    channel.waitForConfirmsOrDie(5000);
                    return null;
                });
                Files.delete(file);
            }
        } catch (Exception e) {
            log.warn("Event relay paused: {}", e.getMessage());
        }
    }
}
