package com.kobeay.couple_schedule.server.notification.dto;

import com.kobeay.couple_schedule.server.notification.entity.NotificationSetting;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class NotificationSettingResponse {
    private boolean notificationEnabled;
    private boolean personalScheduleEnabled;
    private boolean coupleScheduleEnabled;
    private boolean personalReminderEnabled;
    private boolean coupleReminderEnabled;
    private int personalReminderMinutes;
    private int coupleReminderMinutes;

    public static NotificationSettingResponse from(NotificationSetting setting) {
        return new NotificationSettingResponse(
                setting.isNotificationEnabled(),
                setting.isPersonalScheduleEnabled(),
                setting.isCoupleScheduleEnabled(),
                setting.isPersonalReminderEnabled(),
                setting.isCoupleReminderEnabled(),
                setting.getPersonalReminderMinutes(),
                setting.getCoupleReminderMinutes()
        );
    }
}