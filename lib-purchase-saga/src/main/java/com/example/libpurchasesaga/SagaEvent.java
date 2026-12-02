package com.example.libpurchasesaga;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * 희망도서 Saga 이벤트. 세 서비스(희망도서, 구매, 도서)가 같은 모양을 사용한다.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SagaEvent {
    private String eventId;
    private String eventType;
    private String requestId;
    private String isbn;
    private String title;
    private String author;
    private String publisher;
    private Integer price;
    private String reason;

    public SagaEvent(String eventType, String requestId, String isbn, String title, String author,
                     String publisher, Integer price, String reason) {
        this(UUID.randomUUID().toString(), eventType, requestId, isbn, title, author, publisher, price, reason);
    }

    /** 같은 도서 정보로 다음 단계 이벤트를 만든다 */
    public SagaEvent next(String nextType, String nextReason) {
        return new SagaEvent(nextType, requestId, isbn, title, author, publisher, price, nextReason);
    }
}
