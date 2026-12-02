package com.example.mallproduct;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StockSagaConsumer {

    private final InventoryService inventoryService;
    private final StockProducer stockProducer;
    private final SagaEventLogRepository sagaEventLogRepository;

    @KafkaListener(autoStartup = "${app.kafka.listener.auto-startup:true}", topics = "mall-order-events", groupId = "mall-product-service-group")
    public void consumeOrderEvent(SagaEvent event) {
        log.info("[PRODUCT] order event received = {}", event);

        if (isDuplicateIncomingEvent(event)) {
            log.warn("[PRODUCT] duplicate order event ignored. eventType={}, orderId={}",
                    event.getEventType(), event.getOrderId());
            return;
        }

        saveEvent(event);

        switch (event.getEventType()) {
            case "OrderCreated" -> {
                boolean ok = inventoryService.reserve(event.getOptionId(), event.getQuantity());

                if (ok) {
                    SagaEvent result = new SagaEvent(
                            "StockReserved",
                            event.getOrderId(),
                            event.getProductId(),
                            event.getOptionId(),
                            event.getQuantity(),
                            event.getAmount(),
                            null
                    );
                    stockProducer.publish(result);
                    saveEvent(result);
                } else {
                    SagaEvent result = new SagaEvent(
                            "StockFailed",
                            event.getOrderId(),
                            event.getProductId(),
                            event.getOptionId(),
                            event.getQuantity(),
                            event.getAmount(),
                            "옵션 재고 부족"
                    );
                    stockProducer.publish(result);
                    saveEvent(result);
                }
            }

            case "OrderCancelled" -> {
                // 재고 차감이 일어난 주문만 복구 (재고 부족으로 취소된 주문은 복구할 재고가 없음)
                if (!sagaEventLogRepository.existsByEventTypeAndOrderId("StockReserved", event.getOrderId())) {
                    log.info("[PRODUCT] no reserved stock to release. orderId={}", event.getOrderId());
                    return;
                }
                inventoryService.release(event.getOptionId(), event.getQuantity());
                log.info("[PRODUCT] compensation completed for orderId={}", event.getOrderId());

                SagaEvent result = new SagaEvent(
                        "StockReleased",
                        event.getOrderId(),
                        event.getProductId(),
                        event.getOptionId(),
                        event.getQuantity(),
                        event.getAmount(),
                        null
                );
                stockProducer.publish(result);
                saveEvent(result);
            }
            default -> log.info("[PRODUCT] ignored eventType={}", event.getEventType());
        }
    }

    private void saveEvent(SagaEvent event) {
        sagaEventLogRepository.save(SagaEventLog.from(event));
    }

    private boolean isDuplicateIncomingEvent(SagaEvent event) {
        if (event == null || event.getEventType() == null || event.getOrderId() == null) {
            return false;
        }
        return sagaEventLogRepository.existsByEventTypeAndOrderId(event.getEventType(), event.getOrderId());
    }
}
