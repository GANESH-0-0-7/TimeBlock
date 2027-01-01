package com.timeblock.common.event;

import org.springframework.jdbc.core.JdbcTemplate;

/** Idempotent consumption. Call inside the transaction that applies the event's effects. */
public class EventInbox {
    private final JdbcTemplate jdbc;

    public EventInbox(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** @return false if this event was already processed. */
    public boolean firstDelivery(DomainEvent event) {
        return jdbc.update("insert into processed_events(event_id) values (?) on conflict do nothing", event.eventId()) == 1;
    }
}
