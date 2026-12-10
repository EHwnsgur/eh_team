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

    public static final String CUSTOMER_CANCEL_REASON = "고객 주문 취소";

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

    /**
     * 고객 주문 취소. 이미 취소된 주문만 막는다.
     * OrderCancelled가 발행되면 상품 서비스가 차감했던 재고를 복구한다(재고 차감 전이면 복구할 것이 없음).
     */
    public Order cancelByCustomer(String orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("order not found: " + orderId));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new IllegalStateException("이미 취소된 주문입니다.");
        }
        cancelOrder(orderId, CUSTOMER_CANCEL_REASON);
        return orderRepository.findById(orderId).orElse(order);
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
