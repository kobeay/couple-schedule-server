package com.kobeay.couple_schedule.server.notification.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class NotificationSettingCreateRequest {
    @NotNull(message = "알림 허용 여부를 선택해 주세요.")
    private Boolean notificationEnabled;
}
