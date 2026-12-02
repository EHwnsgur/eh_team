package com.example.mallproduct;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SagaEventLogRepository extends JpaRepository<SagaEventLog, Long> {

    List<SagaEventLog> findTop200ByOrderByCreatedAtDesc();

    boolean existsByEventTypeAndOrderId(String eventType, String orderId);
}
