package com.kobeay.couple_schedule.server.notification.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class NotificationSettingRequest {
    private Boolean notificationEnabled;

    private Boolean personalScheduleEnabled;

    private Boolean coupleScheduleEnabled;

    private Boolean personalReminderEnabled;

    private Boolean coupleReminderEnabled;

    private Integer personalReminderMinutes;

    private Integer coupleReminderMinutes;
}