package com.example.mallrestockalert;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 운영자 알림 발송 설정 (한 행만 사용, id = 1).
 * 발송 채널은 이메일 하나만 사용한다.
 */
@Entity
@Table(name = "alert_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AlertSetting {

    public static final long SINGLE_ID = 1L;

    /** AUTO: 재입고 이벤트 수신 시 자동 발송 / MANUAL: 운영자가 발송 버튼으로 발송 */
    public static final String MODE_AUTO = "AUTO";
    public static final String MODE_MANUAL = "MANUAL";

    /** ALL: 대기 중인 신청자 전체 / FIFO: 신청 순서대로 재고 수량만큼 */
    public static final String TARGET_ALL = "ALL";
    public static final String TARGET_FIFO = "FIFO";

    public static final String CHANNEL_EMAIL = "EMAIL";

    @Id
    private Long id;

    @Column(name = "send_mode", nullable = false, length = 10)
    private String sendMode;

    @Column(name = "min_stock", nullable = false)
    private Integer minStock;

    @Column(name = "target_mode", nullable = false, length = 10)
    private String targetMode;

    @Column(name = "channel", nullable = false, length = 10)
    private String channel;

    public static AlertSetting defaults() {
        return new AlertSetting(SINGLE_ID, MODE_AUTO, 1, TARGET_ALL, CHANNEL_EMAIL);
    }
}
