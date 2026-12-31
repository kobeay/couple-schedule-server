package com.kobeay.couple_schedule.server.notification.entity;

import com.kobeay.couple_schedule.server.user.entity.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "notification_setting")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(nullable = false)
    private boolean notificationEnabled;

    @Column(nullable = false)
    private boolean personalScheduleEnabled;

    @Column(nullable = false)
    private boolean coupleScheduleEnabled;

    @Column(nullable = false)
    private boolean personalReminderEnabled;

    @Column(nullable = false)
    private boolean coupleReminderEnabled;

    @Column(nullable = false)
    private int personalReminderMinutes;

    @Column(nullable = false)
    private int coupleReminderMinutes;

    public NotificationSetting(User user, boolean notificationEnabled) {
        this.user = user;
        this.notificationEnabled = notificationEnabled;
        this.personalScheduleEnabled = true;
        this.coupleScheduleEnabled = true;
        this.personalReminderEnabled = true;
        this.coupleReminderEnabled = true;
        this.personalReminderMinutes = 30;
        this.coupleReminderMinutes = 30;
    }

    public void updateNotificationEnabled(boolean notificationEnabled) {
        this.notificationEnabled = notificationEnabled;
    }

    public void updatePersonalScheduleEnabled(boolean personalScheduleEnabled) {
        this.personalScheduleEnabled = personalScheduleEnabled;
    }

    public void updateCoupleScheduleEnabled(boolean coupleScheduleEnabled) {
        this.coupleScheduleEnabled = coupleScheduleEnabled;
    }

    public void updatePersonalReminderEnabled(boolean personalReminderEnabled) {
        this.personalReminderEnabled = personalReminderEnabled;
    }

    public void updateCoupleReminderEnabled(boolean coupleReminderEnabled) {
        this.coupleReminderEnabled = coupleReminderEnabled;
    }

    public void updatePersonalReminderMinutes(int personalReminderMinutes) {
        this.personalReminderMinutes = personalReminderMinutes;
    }

    public void updateCoupleReminderMinutes(int coupleReminderMinutes) {
        this.coupleReminderMinutes = coupleReminderMinutes;
    }
}