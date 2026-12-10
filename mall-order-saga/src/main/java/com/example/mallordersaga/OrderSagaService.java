package com.example.mallordersaga;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;


@Service
@RequiredArgsConstructor
public class OrderSagaService {

    private final OrderRepository orderRepository;
    private final OrderProducer orderProducer;
    private final SagaEventLogRepository sagaEventLogRepository;
    private final Clock clock;

    public Order createOrder(ProductClient.OptionResponse option, int quantity) {
        String orderId = UUID.randomUUID().toString();

        Order order = new Order(
                orderId,
                option.productId(),
                option.optionId(),
                option.productName(),
                option.size(),
                option.color(),
                quantity,
                option.price() * quantity,
                OrderStatus.CREATED,
                null,
                LocalDateTime.now(clock)
        );
        orderRepository.save(order);

        SagaEvent event = new SagaEvent(
                "OrderCreated",
                order.getOrderId(),
                order.getProductId(),
                order.getOptionId(),
                order.getQuantity(),
                order.getAmount(),
                null
        );
        sagaEventLogRepository.save(SagaEventLog.of("ORDER_SERVICE", event));
        orderProducer.publishOrderCreated(event);
        return order;
    }

    public void markStockReserved(String orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.CREATED) {
            return;
        }

        order.setStatus(OrderStatus.STOCK_RESERVED);
        orderRepository.save(order);

        SagaEvent event = new SagaEvent(
                "StockReserved",
                orderId,
                order.getProductId(),
                order.getOptionId(),
                order.getQuantity(),
                order.getAmount(),
                null
        );
        sagaEventLogRepository.save(SagaEventLog.of("ORDER_SERVICE", event));
    }

    public void markCompleted(String orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.STOCK_RESERVED) {
            return;
        }

        order.setStatus(OrderStatus.COMPLETED);
        orderRepository.save(order);

        SagaEvent event = new SagaEvent(
                "OrderCompleted",
                orderId,
                order.getProductId(),
                order.getOptionId(),
                order.getQuantity(),
                order.getAmount(),
                null
        );
        sagaEventLogRepository.save(SagaEventLog.of("ORDER_SERVICE", event));
    }

    /** 보상 트랜잭션 시작: 주문 취소 후 OrderCancelled 발행 → 상품 서비스가 재고 복구 */
    public void cancelOrder(String orderId, String reason) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() == OrderStatus.CANCELLED) {
            return;
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setReason(reason);
        orderRepository.save(order);

        SagaEvent cancelEvent = new SagaEvent(
                "OrderCancelled",
                order.getOrderId(),
                order.getProductId(),
                order.getOptionId(),
                order.getQuantity(),
                order.getAmount(),
                reason
        );
        sagaEventLogRepository.save(SagaEventLog.of("ORDER_SERVICE", cancelEvent));
        orderProducer.publishOrderCancelled(cancelEvent);
    }

    public void logIncomingEvent(String source, SagaEvent event) {
        sagaEventLogRepository.save(SagaEventLog.of(source, event));
    }

    public boolean isDuplicateIncomingEvent(String source, SagaEvent event) {
        if (isBlank(event.getEventId())) {
            return false;
        }
        return sagaEventLogRepository.existsBySourceAndEventId(source, event.getEventId());
    }

    public List<Order> findAll() {
        return orderRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<SagaEventLog> findAllEvents() {
        return sagaEventLogRepository.findAllByOrderByCreatedAtDesc();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
