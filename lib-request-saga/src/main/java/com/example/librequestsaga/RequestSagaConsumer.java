package com.example.librequestsaga;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RequestSagaConsumer {

    private final RequestSagaService requestSagaService;

    @KafkaListener(autoStartup = "${app.kafka.listener.auto-startup:true}", topics = "lib-purchase-events", groupId = "lib-request-service-group")
    public void consumePurchaseEvent(SagaEvent event) {
        if (event == null || requestSagaService.isDuplicate(event)) {
            return;
        }
        log.info("[REQUEST] purchase event received = {}", event);
        requestSagaService.logIncoming("PURCHASE_SERVICE", event);

        switch (event.getEventType()) {
            case "PurchaseCompleted" -> requestSagaService.markPurchased(event.getRequestId());
            case "PurchaseFailed" -> requestSagaService.cancel(event.getRequestId(), "구매 실패: " + event.getReason());
            case "PurchaseCancelled" -> requestSagaService.cancel(event.getRequestId(), event.getReason());
            default -> log.info("[REQUEST] ignored eventType={}", event.getEventType());
        }
    }

    @KafkaListener(autoStartup = "${app.kafka.listener.auto-startup:true}", topics = "lib-book-events", groupId = "lib-request-service-group")
    public void consumeBookEvent(SagaEvent event) {
        if (event == null || requestSagaService.isDuplicate(event)) {
            return;
        }
        log.info("[REQUEST] book event received = {}", event);
        requestSagaService.logIncoming("BOOK_SERVICE", event);

        // ShelveFailed는 구매 서비스가 구매를 취소한 뒤 PurchaseCancelled로 알려 준다
        if ("BookShelved".equals(event.getEventType())) {
            requestSagaService.markShelvedAndNotify(event.getRequestId(), event.getReason());
        }
    }
}
