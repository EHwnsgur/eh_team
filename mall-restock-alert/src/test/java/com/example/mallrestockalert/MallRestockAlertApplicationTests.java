package com.example.mallrestockalert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class MallRestockAlertApplicationTests {

	@MockitoBean
	private ProductClient productClient;

	@Autowired
	private RestockAlertController restockAlertController;

	@Autowired
	private RestockAlertConsumer restockAlertConsumer;

	@Autowired
	private RestockSubscriptionRepository subscriptionRepository;

	@Autowired
	private RestockNotificationRepository notificationRepository;

	@BeforeEach
	void setUp() {
		notificationRepository.deleteAll();
		subscriptionRepository.deleteAll();
		when(productClient.getOption("TS100-L-BLACK")).thenReturn(
				new ProductClient.OptionResponse("TS100-L-BLACK", "TS100", "베이직 반팔 티셔츠", "L", "BLACK", 19000, 0));
		when(productClient.getOption("TS100-M-BLACK")).thenReturn(
				new ProductClient.OptionResponse("TS100-M-BLACK", "TS100", "베이직 반팔 티셔츠", "M", "BLACK", 19000, 10));
	}

	@Test
	void subscribeToSoldOutOptionIsWaiting() {
		RestockSubscription s = subscribe("TS100-L-BLACK", "hong@example.com");

		assertThat(s.getStatus()).isEqualTo(SubscriptionStatus.WAITING);
		assertThat(s.getProductName()).isEqualTo("베이직 반팔 티셔츠");
		assertThat(s.getSize()).isEqualTo("L");
	}

	@Test
	void subscribeToInStockOptionIsRejected() {
		assertThatThrownBy(() -> subscribe("TS100-M-BLACK", "hong@example.com"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void duplicateSubscriptionIsRejected() {
		subscribe("TS100-L-BLACK", "hong@example.com");

		assertThatThrownBy(() -> subscribe("TS100-L-BLACK", "hong@example.com"))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void restockEventSendsAlertToWaitingSubscribers() {
		subscribe("TS100-L-BLACK", "hong@example.com");
		subscribe("TS100-L-BLACK", "kim@example.com");

		restockAlertConsumer.consumeStockEvent(
				new SagaEvent("StockRestocked", null, "TS100", "TS100-L-BLACK", 4, null, "재입고"));

		assertThat(subscriptionRepository.findAll())
				.allMatch(s -> s.getStatus() == SubscriptionStatus.SENT && s.getNotifiedAt() != null);
		List<RestockNotification> sent = notificationRepository.findAll();
		assertThat(sent).hasSize(2);
		assertThat(sent.get(0).getMessage()).contains("베이직 반팔 티셔츠", "L / BLACK", "재입고");
	}

	@Test
	void otherStockEventsDoNotSendAlerts() {
		subscribe("TS100-L-BLACK", "hong@example.com");

		restockAlertConsumer.consumeStockEvent(
				new SagaEvent("StockReserved", "order-1", "TS100", "TS100-L-BLACK", 1, 19000, null));

		assertThat(notificationRepository.findAll()).isEmpty();
		assertThat(subscriptionRepository.findAll()).allMatch(s -> s.getStatus() == SubscriptionStatus.WAITING);
	}

	private RestockSubscription subscribe(String optionId, String contact) {
		return restockAlertController.subscribe(
				new RestockAlertController.SubscribeRequest(optionId, "홍길동", contact));
	}

}
