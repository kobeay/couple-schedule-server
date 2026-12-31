package com.kobeay.couple_schedule.server.notification.controller;

import com.kobeay.couple_schedule.server.notification.dto.NotificationResponse;
import com.kobeay.couple_schedule.server.notification.dto.NotificationSettingCreateRequest;
import com.kobeay.couple_schedule.server.notification.dto.NotificationSettingRequest;
import com.kobeay.couple_schedule.server.notification.dto.NotificationSettingResponse;
import com.kobeay.couple_schedule.server.notification.entity.NotificationType;
import com.kobeay.couple_schedule.server.notification.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping("/settings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void createNotificationSetting(
            Authentication authentication,
            @Valid @RequestBody NotificationSettingCreateRequest request
    ) {
        Long userId = (Long) authentication.getPrincipal();

        notificationService.createNotificationSetting(userId, request);
    }

    @GetMapping("/settings")
    public NotificationSettingResponse getNotificationSetting(
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();

        return notificationService.getNotificationSetting(userId);
    }

    @PatchMapping("/settings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateNotificationSetting(
            Authentication authentication,
            @Valid @RequestBody NotificationSettingRequest request
    ) {
        Long userId = (Long) authentication.getPrincipal();

        notificationService.updateNotificationSetting(userId, request);
    }

    @PostMapping("/test")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void createNotification(
            Authentication authentication,
            @RequestParam String title,
            @RequestParam String subtitle,
            @RequestParam NotificationType notificationType
    ) {
        Long userId = (Long) authentication.getPrincipal();

        notificationService.createNotification(userId, title, subtitle, notificationType);
    }

    @GetMapping
    public List<NotificationResponse> getNotifications(
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();

        return notificationService.getNotifications(userId);
    }

    @GetMapping("/unread")
    public boolean hasUnreadNotifications(
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();

        return notificationService.hasUnreadNotifications(userId);
    }

    @PatchMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllAsRead(
            Authentication authentication
    ) {
        Long userId = (Long) authentication.getPrincipal();

        notificationService.markAllAsRead(userId);
    }
}
