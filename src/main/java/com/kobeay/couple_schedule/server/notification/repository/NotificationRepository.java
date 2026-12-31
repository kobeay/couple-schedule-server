package com.kobeay.couple_schedule.server.notification.repository;

import com.kobeay.couple_schedule.server.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByUserIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
            Long userId,
            LocalDateTime createdAt
    );

    boolean existsByUserIdAndIsReadFalseAndCreatedAtGreaterThanEqual(
            Long userId,
            LocalDateTime createdAt
    );

    List<Notification> findByUserIdAndIsReadFalseAndCreatedAtGreaterThanEqual(
            Long userId,
            LocalDateTime createdAt
    );
}
