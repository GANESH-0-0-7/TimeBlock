package com.timeblock.common.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Transactional outbox. Events are written in the caller's transaction and relayed to RabbitMQ
 * afterwards, so a broker outage delays delivery instead of losing events.
 */
public class Outbox {
    private static final Logger log = LoggerFactory.getLogger(Outbox.class);
    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;

    public Outbox(JdbcTemplate jdbc, RabbitTemplate rabbit, ObjectMapper json) {
        this.jdbc = jdbc;
        this.rabbit = rabbit;
        this.json = json;
    }

    public void add(DomainEvent event) {
        try {
            jdbc.update("insert into outbox_events(id, type, payload) values (?, ?, ?)",
                    event.eventId(), event.type(), json.writeValueAsString(event));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Scheduled(fixedDelay = 1000)
    public void relay() {
        var rows = jdbc.queryForList(
                "select id, type, payload from outbox_events where published_at is null order by created_at limit 100");
        for (var row : rows) {
            try {
                var message = MessageBuilder.withBody(((String) row.get("payload")).getBytes(java.nio.charset.StandardCharsets.UTF_8))
                        .setContentType("application/json").setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
                rabbit.invoke(channel -> {
                    channel.send(DomainEvent.EXCHANGE, (String) row.get("type"), message);
                    channel.waitForConfirmsOrDie(5000); // only then is the event safe to mark as published
                    return null;
                });
                jdbc.update("update outbox_events set published_at = now() where id = ?", (UUID) row.get("id"));
            } catch (Exception e) {
                log.warn("Event relay paused, broker unavailable: {}", e.getMessage());
                return;
            }
        }
    }
}
