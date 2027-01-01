package com.timeblock.common.event;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record DomainEvent(UUID eventId, String type, Instant occurredAt, UUID actorId, String actorName,
                          Map<String, Object> data) {
    public static final String EXCHANGE = "timeblock.events";
    public static final String DEAD_LETTER_EXCHANGE = "timeblock.events.dlx";

    public static DomainEvent of(String type, UUID actorId, String actorName, Map<String, Object> data) {
        return new DomainEvent(UUID.randomUUID(), type, Instant.now(), actorId, actorName, data);
    }

    public String text(String key) { Object v = data.get(key); return v == null ? null : v.toString(); }
    public UUID uuid(String key) { String v = text(key); return v == null ? null : UUID.fromString(v); }
    public boolean flag(String key) { return Boolean.TRUE.equals(data.get(key)); }

    public List<UUID> uuids(String key) {
        return data.get(key) instanceof List<?> l ? l.stream().map(x -> UUID.fromString(x.toString())).toList() : List.of();
    }
}
