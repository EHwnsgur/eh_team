package com.example.mallrestockalert;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestockAlertConsumer {

    private final RestockAlertService restockAlertService;

    @KafkaListener(autoStartup = "${app.kafka.listener.auto-startup:true}", topics = "mall-stock-events", groupId = "mall-restock-alert-group")
    public void consumeStockEvent(SagaEvent event) {
        if (event == null || !"StockRestocked".equals(event.getEventType())) {
            return;
        }
        log.info("[ALERT] restock event received = {}", event);

        int sent = restockAlertService.sendRestockAlerts(event.getOptionId(), event.getQuantity());
        log.info("[ALERT] optionId={} notifications sent={}", event.getOptionId(), sent);
    }
}
