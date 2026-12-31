package com.kobeay.couple_schedule.server.notification.service;

import com.kobeay.couple_schedule.server.notification.dto.NotificationResponse;
import com.kobeay.couple_schedule.server.notification.dto.NotificationSettingCreateRequest;
import com.kobeay.couple_schedule.server.notification.dto.NotificationSettingRequest;
import com.kobeay.couple_schedule.server.notification.dto.NotificationSettingResponse;
import com.kobeay.couple_schedule.server.notification.entity.Notification;
import com.kobeay.couple_schedule.server.notification.entity.NotificationSetting;
import com.kobeay.couple_schedule.server.notification.entity.NotificationType;
import com.kobeay.couple_schedule.server.notification.repository.NotificationRepository;
import com.kobeay.couple_schedule.server.notification.repository.NotificationSettingRepository;
import com.kobeay.couple_schedule.server.user.entity.User;
import com.kobeay.couple_schedule.server.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationService {
    private final UserRepository userRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final NotificationRepository notificationRepository;

    public NotificationService(UserRepository userRepository, NotificationSettingRepository notificationSettingRepository, NotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.notificationSettingRepository = notificationSettingRepository;
        this.notificationRepository =notificationRepository;
    }

    @Transactional
    public void createNotificationSetting(
            Long userId,
            NotificationSettingCreateRequest request
    ) {
        User user =  userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));

        if (notificationSettingRepository.existsByUserId(userId)) {
            return;
        }

        NotificationSetting setting = new NotificationSetting(
                user,
                request.getNotificationEnabled()
        );

        notificationSettingRepository.save(setting);
    }

    public NotificationSettingResponse getNotificationSetting(Long userId) {
        NotificationSetting setting = notificationSettingRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("알림 설정이 존재하지 않습니다."));

        return NotificationSettingResponse.from(setting);
    }

    @Transactional
    public void updateNotificationSetting(
            Long userId,
            NotificationSettingRequest request
    ) {
        NotificationSetting setting = notificationSettingRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("알림 설정이 존재하지 않습니다."));

        if (request.getNotificationEnabled() != null) {
            setting.updateNotificationEnabled(request.getNotificationEnabled());
        }

        if (request.getPersonalScheduleEnabled() != null) {
            setting.updatePersonalScheduleEnabled(request.getPersonalScheduleEnabled());
        }

        if (request.getCoupleScheduleEnabled() != null) {
            setting.updateCoupleScheduleEnabled(request.getCoupleScheduleEnabled());
        }

        if (request.getPersonalReminderEnabled() != null) {
            setting.updatePersonalReminderEnabled(request.getPersonalReminderEnabled());
        }

        if (request.getCoupleReminderEnabled() != null) {
            setting.updateCoupleReminderEnabled(request.getCoupleReminderEnabled());
        }

        if (request.getPersonalReminderMinutes() != null) {
            setting.updatePersonalReminderMinutes(request.getPersonalReminderMinutes());
        }

        if (request.getCoupleReminderMinutes() != null) {
            setting.updateCoupleReminderMinutes(request.getCoupleReminderMinutes());
        }
    }

    private boolean canSendNotification(
            Long userId,
            NotificationType notificationType
    ) {
        NotificationSetting setting = notificationSettingRepository.findByUserId(userId)
                .orElse(null);

        if (setting == null || !setting.isNotificationEnabled()) {
            return false;
        }

        return switch (notificationType) {
            case PERSONAL_SCHEDULE_CREATED,
                 PERSONAL_SCHEDULE_UPDATED,
                 PERSONAL_SCHEDULE_DELETED ->
                    setting.isPersonalScheduleEnabled();

            case COUPLE_SCHEDULE_CREATED,
                 COUPLE_SCHEDULE_UPDATED,
                 COUPLE_SCHEDULE_DELETED ->
                    setting.isCoupleScheduleEnabled();

            case PERSONAL_SCHEDULE_REMINDER ->
                    setting.isPersonalReminderEnabled();

            case COUPLE_SCHEDULE_REMINDER ->
                    setting.isCoupleReminderEnabled();
        };
    }

    @Transactional
    public void createNotification(
            Long userId,
            String title,
            String subtitle,
            NotificationType notificationType
    ) {
        if (!canSendNotification(userId, notificationType)) {
            return;
        }

        User user =  userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자입니다."));

        Notification notification = new Notification(
                user,
                title,
                subtitle,
                notificationType
        );

        notificationRepository.save(notification);
    }

    @Transactional
    public List<NotificationResponse> getNotifications(Long userId) {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(14);

        List<Notification> notifications = notificationRepository
                .findByUserIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(userId, cutoff);

        return notifications.stream()
                .map(NotificationResponse::from)
                .toList();
    }

    @Transactional
    public boolean hasUnreadNotifications(Long userId) {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(14);

        return notificationRepository
                .existsByUserIdAndIsReadFalseAndCreatedAtGreaterThanEqual(userId, cutoff);
    }

    @Transactional
    public void markAllAsRead(Long userId) {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(14);

        List<Notification> notifications = notificationRepository
                .findByUserIdAndIsReadFalseAndCreatedAtGreaterThanEqual(userId, cutoff);

        notifications.forEach(Notification::markAsRead);
    }
}
