package com.example.libpurchasesaga;

import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PurchaseProducer {

    private final KafkaTemplate<String, SagaEvent> kafkaTemplate;

    public void publish(SagaEvent event) {
        kafkaTemplate.send("lib-purchase-events", event.getRequestId(), event);
    }
}
