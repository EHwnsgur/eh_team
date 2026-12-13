package com.example.mallrestockalert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 발송된 재입고 알림(이메일) 기록 */
@Entity
@Table(name = "restock_notifications")
@Getter
@Setter
@NoArgsConstructor
public class RestockNotification {

    public static final String RESULT_SENT = "SENT";
    public static final String RESULT_FAILED = "FAILED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subscription_id", nullable = false)
    private Long subscriptionId;

    @Column(name = "option_id", nullable = false, length = 100)
    private String optionId;

    @Column(name = "product_name", length = 200)
    private String productName;

    @Column(name = "customer_name", length = 100)
    private String customerName;

    @Column(name = "contact", length = 200)
    private String contact;

    @Column(name = "message", length = 500)
    private String message;

    /** 발송 채널: 이메일만 사용 */
    @Column(name = "channel", length = 10)
    private String channel;

    /** SENT / FAILED (예전 기록은 null = SENT) */
    @Column(name = "result", length = 10)
    private String result;

    /** 메일 서버 설정이 없어 실제 메일 대신 기록만 남긴 경우 true */
    @Column(name = "simulated")
    private Boolean simulated;

    @Column(name = "error_message", length = 300)
    private String errorMessage;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;

    public boolean isSuccess() {
        return !RESULT_FAILED.equals(result);
    }
}
