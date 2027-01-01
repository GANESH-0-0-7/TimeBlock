package com.timeblock.notification.controller;

import com.timeblock.common.security.CurrentUser;
import com.timeblock.notification.dto.NotificationDtos.*;
import com.timeblock.notification.repository.NotificationRepository;
import com.timeblock.notification.service.LiveStream;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationRepository notifications;
    private final LiveStream stream;

    public NotificationController(NotificationRepository notifications, LiveStream stream) {
        this.notifications = notifications;
        this.stream = stream;
    }

    @GetMapping
    Inbox inbox(@AuthenticationPrincipal CurrentUser user) { return notifications.inbox(user.id()); }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter stream(@AuthenticationPrincipal CurrentUser user) { return stream.subscribe(user.id()); }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) { notifications.markRead(user.id(), id); }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll(@AuthenticationPrincipal CurrentUser user) { notifications.markAllRead(user.id()); }

    @GetMapping("/preferences")
    Preferences preferences(@AuthenticationPrincipal CurrentUser user) { return notifications.preferences(user.id()); }

    @PutMapping("/preferences")
    Preferences save(@AuthenticationPrincipal CurrentUser user, @RequestBody Preferences preferences) {
        notifications.save(user.id(), preferences);
        return preferences;
    }
}
