package com.example.libpurchasesaga;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SagaEventLogRepository extends JpaRepository<SagaEventLog, Long> {

    List<SagaEventLog> findTop200ByOrderByCreatedAtDesc();

    /** 같은 이벤트를 두 번 처리하지 않도록 (Kafka 중복 수신 대비) */
    boolean existsByEventId(String eventId);
}
