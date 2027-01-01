package com.timeblock.notification.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class NotificationDtos {
    private NotificationDtos() {}

    public record Notification(UUID id, String type, String title, String link, boolean isRead, OffsetDateTime createdAt) {}
    public record Inbox(List<Notification> items, long unread) {}
    public record Preferences(boolean pullRequests, boolean issues, boolean repositoryActivity, boolean email) {}
}
