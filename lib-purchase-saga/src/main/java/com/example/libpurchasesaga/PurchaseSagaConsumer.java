package com.example.libpurchasesaga;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PurchaseSagaConsumer {

    private final PurchaseService purchaseService;
    private final PurchaseProducer purchaseProducer;
    private final SagaEventLogRepository sagaEventLogRepository;

    /** 사서가 승인한 희망도서를 구매한다 */
    @KafkaListener(autoStartup = "${app.kafka.listener.auto-startup:true}", topics = "lib-request-events", groupId = "lib-purchase-service-group")
    public void consumeRequestEvent(SagaEvent event) {
        if (event == null || !"RequestApproved".equals(event.getEventType()) || isDuplicate(event)) {
            return;
        }
        log.info("[PURCHASE] request event received = {}", event);
        sagaEventLogRepository.save(SagaEventLog.of("REQUEST_SERVICE", event));

        SagaEvent result;
        try {
            purchaseService.purchase(event);
            result = event.next("PurchaseCompleted", null);
        } catch (IllegalStateException ex) {
            result = event.next("PurchaseFailed", ex.getMessage());
        }
        publish(result);
    }

    /** 보상 트랜잭션: 입고 실패 → 구매 취소(예산 복구) → PurchaseCancelled 발행 */
    @KafkaListener(autoStartup = "${app.kafka.listener.auto-startup:true}", topics = "lib-book-events", groupId = "lib-purchase-service-group")
    public void consumeBookEvent(SagaEvent event) {
        if (event == null || !"ShelveFailed".equals(event.getEventType()) || isDuplicate(event)) {
            return;
        }
        log.info("[PURCHASE] book event received = {}", event);
        sagaEventLogRepository.save(SagaEventLog.of("BOOK_SERVICE", event));

        if (purchaseService.cancel(event.getRequestId(), event.getReason())) {
            publish(event.next("PurchaseCancelled", "입고 실패로 구매 취소: " + event.getReason()));
            log.info("[PURCHASE] compensation completed for requestId={}", event.getRequestId());
        }
    }

    private void publish(SagaEvent result) {
        sagaEventLogRepository.save(SagaEventLog.of("PURCHASE_SERVICE", result));
        purchaseProducer.publish(result);
    }

    private boolean isDuplicate(SagaEvent event) {
        boolean dup = event.getEventId() != null && sagaEventLogRepository.existsByEventId(event.getEventId());
        if (dup) {
            log.info("[PURCHASE] duplicate event ignored. eventId={}", event.getEventId());
        }
        return dup;
    }
}
