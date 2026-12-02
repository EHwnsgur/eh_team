package com.example.mallrestockalert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RestockSubscriptionRepository extends JpaRepository<RestockSubscription, Long> {

    List<RestockSubscription> findAllByOrderByCreatedAtDesc();

    List<RestockSubscription> findAllByOptionIdAndStatus(String optionId, SubscriptionStatus status);

    boolean existsByOptionIdAndContactAndStatus(String optionId, String contact, SubscriptionStatus status);
}
