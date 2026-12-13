package com.example.mallordersaga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class MallOrderSagaApplicationTests {

    @MockitoBean
    private KafkaTemplate<String, SagaEvent> kafkaTemplate;

    @MockitoBean
    private ProductClient productClient;

    @Autowired
    private OrderController orderController;

    @Autowired
    private OrderSagaConsumer orderSagaConsumer;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SagaEventLogRepository sagaEventLogRepository;

    @BeforeEach
    void setUp() {
        orderRepository.deleteAll();
        sagaEventLogRepository.deleteAll();
        when(productClient.getOption("TS100-M-BLACK")).thenReturn(
                new ProductClient.OptionResponse("TS100-M-BLACK", "TS100", "베이직 반팔 티셔츠", "M", "BLACK", 19000, 10));
    }

    @Test
    void createOrderCalculatesAmountAndPublishesOrderCreated() {
        Order order = createOrder(2);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(order.getAmount()).isEqualTo(38000);
        assertThat(order.getSize()).isEqualTo("M");
        assertThat(order.getColor()).isEqualTo("BLACK");
        verify(kafkaTemplate).send(eq("mall-order-events"), eq(order.getOrderId()),
                argThat(e -> "OrderCreated".equals(e.getEventType()) && "TS100-M-BLACK".equals(e.getOptionId())));
    }

    @Test
    void stockReservedThenPaymentCompletedCompletesOrder() {
        Order order = createOrder(1);

        orderSagaConsumer.consumeStockEvent(event("StockReserved", order, null));
        assertThat(statusOf(order)).isEqualTo(OrderStatus.STOCK_RESERVED);

        orderSagaConsumer.consumePaymentEvent(event("PaymentCompleted", order, null));
        assertThat(statusOf(order)).isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void stockFailedCancelsOrder() {
        Order order = createOrder(3);

        orderSagaConsumer.consumeStockEvent(event("StockFailed", order, "옵션 재고 부족"));

        Order saved = orderRepository.findById(order.getOrderId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(saved.getReason()).isEqualTo("옵션 재고 부족");
    }

    @Test
    void paymentFailedCancelsOrderAndPublishesCompensation() {
        Order order = createOrder(3);
        orderSagaConsumer.consumeStockEvent(event("StockReserved", order, null));

        orderSagaConsumer.consumePaymentEvent(event("PaymentFailed", order, "결제 한도 초과"));

        assertThat(statusOf(order)).isEqualTo(OrderStatus.CANCELLED);
        verify(kafkaTemplate).send(eq("mall-order-events"), eq(order.getOrderId()),
                argThat(e -> "OrderCancelled".equals(e.getEventType())));
    }

    @Test
    void customerCancelPublishesOrderCancelledAndLatePaymentIsIgnored() {
        Order order = createOrder(1);
        orderSagaConsumer.consumeStockEvent(event("StockReserved", order, null));

        Order cancelled = orderController.cancel(order.getOrderId());

        assertThat(cancelled.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.getReason()).isEqualTo(OrderSagaService.CUSTOMER_CANCEL_REASON);
        verify(kafkaTemplate).send(eq("mall-order-events"), eq(order.getOrderId()),
                argThat(e -> "OrderCancelled".equals(e.getEventType())));

        // 취소 뒤 늦게 온 결제 완료는 주문을 되살리지 않는다
        orderSagaConsumer.consumePaymentEvent(event("PaymentCompleted", order, null));
        assertThat(statusOf(order)).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void cancellingTwiceIsRejected() {
        Order order = createOrder(1);
        orderController.cancel(order.getOrderId());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> orderController.cancel(order.getOrderId()))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("409");
    }

    @Test
    void restockEventDoesNotChangeOrders() {
        Order order = createOrder(1);
        SagaEvent restocked = new SagaEvent("StockRestocked", null, "TS100", "TS100-M-BLACK", 5, null, "재입고");

        orderSagaConsumer.consumeStockEvent(restocked);

        assertThat(statusOf(order)).isEqualTo(OrderStatus.CREATED);
        verify(kafkaTemplate, never()).send(any(), any(), argThat(e -> "OrderCancelled".equals(e.getEventType())));
    }

    private Order createOrder(int quantity) {
        CreateOrderRequest request = new CreateOrderRequest();
        request.setOptionId("TS100-M-BLACK");
        request.setQuantity(quantity);
        return orderController.create(request);
    }

    private SagaEvent event(String type, Order order, String reason) {
        return new SagaEvent(type, order.getOrderId(), order.getProductId(), order.getOptionId(),
                order.getQuantity(), order.getAmount(), reason);
    }

    private OrderStatus statusOf(Order order) {
        return orderRepository.findById(order.getOrderId()).orElseThrow().getStatus();
    }
}
