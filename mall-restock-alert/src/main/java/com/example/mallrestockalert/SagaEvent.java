package com.example.mallrestockalert;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SagaEvent {
    private String eventType;
    private String orderId;
    private String productId;
    private String optionId;
    private Integer quantity;
    private Integer amount;
    private String reason;
}
