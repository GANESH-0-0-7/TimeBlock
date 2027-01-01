package com.timeblock.notification.service;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Server-sent events for connected browsers (single notification-service instance). */
@Component
public class LiveStream {
    private final Map<UUID, List<SseEmitter>> clients = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID user) {
        SseEmitter emitter = new SseEmitter(15 * 60_000L); // clients reconnect with a fresh access token
        var list = clients.computeIfAbsent(user, id -> new CopyOnWriteArrayList<>());
        if (list.size() >= 5) list.remove(0).complete();
        list.add(emitter);
        Runnable remove = () -> list.remove(emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        send(emitter, "ready", "ok");
        return emitter;
    }

    public void publish(UUID user, Object payload) {
        clients.getOrDefault(user, List.of()).forEach(e -> send(e, "notification", payload));
    }

    @Scheduled(fixedDelay = 20_000)
    public void heartbeat() { clients.values().forEach(l -> l.forEach(e -> send(e, "ping", "ok"))); }

    private void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data));
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
        }
    }
}
