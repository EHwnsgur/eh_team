package com.example.mallrestockalert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RestockNotificationRepository extends JpaRepository<RestockNotification, Long> {

    List<RestockNotification> findTop200ByOrderBySentAtDesc();
}
