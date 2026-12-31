package com.kobeay.couple_schedule.server.notification.dto;

import com.kobeay.couple_schedule.server.notification.entity.NotificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class NotificationTestRequest {

    @NotNull(message = "알림 수신자를 선택해 주세요.")
    private Long userId;

    @NotBlank(message = "알림 제목을 입력해 주세요.")
    private String title;

    @NotBlank(message = "알림 내용을 입력해 주세요.")
    private String subtitle;

    @NotNull(message = "알림 유형을 선택해 주세요.")
    private NotificationType notificationType;
}