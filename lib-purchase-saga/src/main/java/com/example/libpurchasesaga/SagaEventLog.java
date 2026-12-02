package com.example.libpurchasesaga;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "saga_event_logs")
public class SagaEventLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 이 이벤트를 발행한 서비스 (REQUEST_SERVICE / PURCHASE_SERVICE / BOOK_SERVICE) */
    private String source;
    @Column(unique = true)
    private String eventId;
    private String eventType;
    private String requestId;
    private String isbn;
    private String title;
    private Integer price;
    @Column(length = 300)
    private String reason;
    private LocalDateTime createdAt;

    public static SagaEventLog of(String source, SagaEvent event) {
        return new SagaEventLog(
                null,
                source,
                event.getEventId(),
                event.getEventType(),
                event.getRequestId(),
                event.getIsbn(),
                event.getTitle(),
                event.getPrice(),
                event.getReason(),
                LocalDateTime.now()
        );
    }
}
