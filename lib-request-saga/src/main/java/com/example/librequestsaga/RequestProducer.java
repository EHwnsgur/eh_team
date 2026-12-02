package com.example.librequestsaga;

import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RequestProducer {

    private final KafkaTemplate<String, SagaEvent> kafkaTemplate;

    public void publish(SagaEvent event) {
        kafkaTemplate.send("lib-request-events", event.getRequestId(), event);
    }
}
