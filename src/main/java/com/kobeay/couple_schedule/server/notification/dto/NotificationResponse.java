package com.kobeay.couple_schedule.server.notification.dto;

import com.kobeay.couple_schedule.server.notification.entity.Notification;
import com.kobeay.couple_schedule.server.notification.entity.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
public class NotificationResponse {
    private Long id;
    private String title;
    private String subtitle;
    private LocalDateTime createdAt;
    private boolean isRead;
    private NotificationType notificationType;

    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getTitle(),
                notification.getSubtitle(),
                notification.getCreatedAt(),
                notification.isRead(),
                notification.getNotificationType()
        );
    }
}