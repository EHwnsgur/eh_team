package com.example.mallrestockalert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 발송된 재입고 알림 기록 */
@Entity
@Table(name = "restock_notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RestockNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subscription_id", nullable = false)
    private Long subscriptionId;

    @Column(name = "option_id", nullable = false, length = 100)
    private String optionId;

    @Column(name = "customer_name", length = 100)
    private String customerName;

    @Column(name = "contact", length = 200)
    private String contact;

    @Column(name = "message", length = 500)
    private String message;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;
}
