package com.example.mallrestockalert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RestockSubscriptionRepository extends JpaRepository<RestockSubscription, Long> {

    List<RestockSubscription> findAllByOrderByCreatedAtDesc();

    List<RestockSubscription> findAllByOptionIdAndStatus(String optionId, SubscriptionStatus status);

    /** 신청 순서대로 발송할 때 사용 (먼저 신청한 사람부터) */
    List<RestockSubscription> findAllByOptionIdAndStatusOrderByCreatedAtAsc(String optionId, SubscriptionStatus status);

    boolean existsByOptionIdAndContactAndStatus(String optionId, String contact, SubscriptionStatus status);
}
