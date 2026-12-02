package com.example.mallproduct;

import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StockProducer {

    private final KafkaTemplate<String, SagaEvent> kafkaTemplate;

    public void publish(SagaEvent event) {
        // 주문 관련 이벤트는 orderId, 재입고 이벤트는 optionId를 key로 사용
        String key = event.getOrderId() != null ? event.getOrderId() : event.getOptionId();
        kafkaTemplate.send("mall-stock-events", key, event);
    }
}
