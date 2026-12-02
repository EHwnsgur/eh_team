package com.example.libbook;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BookSagaConsumer {

    private final BookService bookService;
    private final BookProducer bookProducer;
    private final SagaEventLogRepository sagaEventLogRepository;

    /** 구매가 끝난 희망도서를 입고(소장 등록)한다 */
    @KafkaListener(autoStartup = "${app.kafka.listener.auto-startup:true}", topics = "lib-purchase-events", groupId = "lib-book-service-group")
    public void consumePurchaseEvent(SagaEvent event) {
        if (event == null || !"PurchaseCompleted".equals(event.getEventType())) {
            return;
        }
        if (event.getEventId() != null && sagaEventLogRepository.existsByEventId(event.getEventId())) {
            log.info("[BOOK] duplicate event ignored. eventId={}", event.getEventId());
            return;
        }
        log.info("[BOOK] purchase event received = {}", event);
        sagaEventLogRepository.save(SagaEventLog.of("PURCHASE_SERVICE", event));

        SagaEvent result;
        try {
            Book book = bookService.shelve(event);
            result = event.next("BookShelved", book.getLocation() + " · " + book.getCallNumber());
        } catch (IllegalArgumentException ex) {
            result = event.next("ShelveFailed", ex.getMessage());
        }
        sagaEventLogRepository.save(SagaEventLog.of("BOOK_SERVICE", result));
        bookProducer.publish(result);
        log.info("[BOOK] {} requestId={}", result.getEventType(), result.getRequestId());
    }
}
