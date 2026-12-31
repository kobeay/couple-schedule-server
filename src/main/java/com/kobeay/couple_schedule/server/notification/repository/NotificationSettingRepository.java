package com.kobeay.couple_schedule.server.notification.repository;

import com.kobeay.couple_schedule.server.notification.entity.NotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {
    boolean existsByUserId(Long userId);
    Optional<NotificationSetting> findByUserId(Long userId);
}