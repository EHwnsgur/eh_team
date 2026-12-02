package com.example.mallpaymentsaga;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.SendResult;

class PaymentConsumerTest {

	private KafkaTemplate<String, SagaMessage> kafkaTemplate;
	private Acknowledgment acknowledgment;
	private PaymentConsumer paymentConsumer;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		kafkaTemplate = mock(KafkaTemplate.class);
		acknowledgment = mock(Acknowledgment.class);
		paymentConsumer = new PaymentConsumer(kafkaTemplate, "mall-payment-events", new BigDecimal("50000"));

		SendResult<String, SagaMessage> result = new SendResult<>(
				new ProducerRecord<>("mall-payment-events", "order-1", new SagaMessage()),
				new RecordMetadata(new TopicPartition("mall-payment-events", 0), 0L, 0, 0L, 0, 0));
		when(kafkaTemplate.send(any(String.class), any(String.class), any(SagaMessage.class)))
				.thenReturn(CompletableFuture.completedFuture(result));
	}

	@Test
	void amountWithinLimitPublishesPaymentCompleted() {
		paymentConsumer.consume(stockReserved(38000), acknowledgment);

		verify(kafkaTemplate).send(eq("mall-payment-events"), eq("order-1"),
				argThat(m -> "PaymentCompleted".equals(m.getEventType()) && "TS100-M-BLACK".equals(m.getOptionId())));
		verify(acknowledgment).acknowledge();
	}

	@Test
	void amountOverLimitPublishesPaymentFailed() {
		paymentConsumer.consume(stockReserved(57000), acknowledgment);

		verify(kafkaTemplate).send(eq("mall-payment-events"), eq("order-1"),
				argThat(m -> "PaymentFailed".equals(m.getEventType()) && "결제 한도 초과".equals(m.getReason())));
		verify(acknowledgment).acknowledge();
	}

	@Test
	void otherStockEventsAreOnlyAcknowledged() {
		SagaMessage restocked = new SagaMessage(null, "StockRestocked", "order-1", "TS100", 4, BigDecimal.ZERO, null);

		paymentConsumer.consume(restocked, acknowledgment);

		verify(kafkaTemplate, never()).send(any(String.class), any(String.class), any(SagaMessage.class));
		verify(acknowledgment).acknowledge();
	}

	private SagaMessage stockReserved(int amount) {
		SagaMessage message = new SagaMessage(null, "StockReserved", "order-1", "TS100", 1, new BigDecimal(amount), null);
		message.setOptionId("TS100-M-BLACK");
		return message;
	}
}
