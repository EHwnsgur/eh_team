package com.example.mallordersaga;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SagaEvent {
    private String eventId;
    private String eventType;
    private String orderId;
    private String productId;
    private String optionId;
    private Integer quantity;
    private Integer amount;
    private String reason;

    public SagaEvent(String eventType, String orderId, String productId, String optionId,
                     Integer quantity, Integer amount, String reason) {
        this(UUID.randomUUID().toString(), eventType, orderId, productId, optionId, quantity, amount, reason);
    }
}
