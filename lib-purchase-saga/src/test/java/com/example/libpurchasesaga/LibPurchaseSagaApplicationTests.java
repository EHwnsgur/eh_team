package com.example.libpurchasesaga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 테스트 설정: 1권 한도 50,000원, 총 예산 100,000원 */
@SpringBootTest
class LibPurchaseSagaApplicationTests {

	@MockitoBean
	private KafkaTemplate<String, SagaEvent> kafkaTemplate;

	@Autowired
	private PurchaseSagaConsumer consumer;

	@Autowired
	private PurchaseService purchaseService;

	@Autowired
	private PurchaseRepository purchaseRepository;

	@Autowired
	private SagaEventLogRepository sagaEventLogRepository;

	@BeforeEach
	void setUp() {
		purchaseRepository.deleteAll();
		sagaEventLogRepository.deleteAll();
	}

	@Test
	void approvedRequestWithinLimitIsPurchased() {
		consumer.consumeRequestEvent(approved("req-1", 32000));

		assertThat(purchaseRepository.findById("req-1")).get()
				.extracting(Purchase::getStatus).isEqualTo(PurchaseStatus.PURCHASED);
		assertThat(purchaseService.budget().used()).isEqualTo(32000);
		verify(kafkaTemplate).send(eq("lib-purchase-events"), eq("req-1"), argThat(e -> "PurchaseCompleted".equals(e.getEventType())));
	}

	@Test
	void bookOverPerBookLimitFails() {
		consumer.consumeRequestEvent(approved("req-2", 58000));

		assertThat(purchaseRepository.findById("req-2")).isEmpty();
		verify(kafkaTemplate).send(eq("lib-purchase-events"), eq("req-2"),
				argThat(e -> "PurchaseFailed".equals(e.getEventType()) && e.getReason().contains("한도")));
	}

	@Test
	void exhaustedBudgetFails() {
		consumer.consumeRequestEvent(approved("req-3", 45000));
		consumer.consumeRequestEvent(approved("req-4", 45000));
		consumer.consumeRequestEvent(approved("req-5", 20000));

		assertThat(purchaseService.budget().remaining()).isEqualTo(10000);
		verify(kafkaTemplate).send(eq("lib-purchase-events"), eq("req-5"),
				argThat(e -> "PurchaseFailed".equals(e.getEventType()) && e.getReason().contains("예산")));
	}

	@Test
	void shelveFailedCancelsPurchaseAndRestoresBudget() {
		consumer.consumeRequestEvent(approved("req-6", 30000));
		assertThat(purchaseService.budget().used()).isEqualTo(30000);

		consumer.consumeBookEvent(new SagaEvent("ShelveFailed", "req-6", "123", "책", "저자", "출판사", 30000, "ISBN 형식 오류"));

		assertThat(purchaseRepository.findById("req-6")).get()
				.extracting(Purchase::getStatus).isEqualTo(PurchaseStatus.CANCELLED);
		assertThat(purchaseService.budget().used()).isZero();
		verify(kafkaTemplate).send(eq("lib-purchase-events"), eq("req-6"), argThat(e -> "PurchaseCancelled".equals(e.getEventType())));
	}

	private SagaEvent approved(String requestId, int price) {
		return new SagaEvent("RequestApproved", requestId, "9791100000017", "클라우드 운영 실무", "강도현", "코드북스", price, null);
	}

}
