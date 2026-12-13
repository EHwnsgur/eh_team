package com.example.mallrestockalert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class RestockStatusTests {

	@MockitoBean
	private ProductClient productClient;

	@Autowired
	private RestockAlertController alertController;

	@Autowired
	private RestockStatusController statusController;

	@Autowired
	private RestockAlertConsumer consumer;

	@Autowired
	private RestockSubscriptionRepository subscriptionRepository;

	@Autowired
	private RestockNotificationRepository notificationRepository;

	@Autowired
	private AlertSettingRepository settingRepository;

	@Autowired
	private RestockPlanRepository planRepository;

	private int stockL = 0;

	@BeforeEach
	void setUp() {
		notificationRepository.deleteAll();
		subscriptionRepository.deleteAll();
		settingRepository.deleteAll();
		planRepository.deleteAll();
		stockL = 0;
		when(productClient.getOption("TS100-L-BLACK")).thenAnswer(inv ->
				new ProductClient.OptionResponse("TS100-L-BLACK", "TS100", "베이직 반팔 티셔츠", "L", "BLACK", 19000, stockL));
		when(productClient.getProducts()).thenAnswer(inv -> List.of(new ProductClient.ProductResponse(
				"TS100", "베이직 반팔 티셔츠", "TOP", 19000, 0L, "", List.of(
						new ProductClient.ProductOption("TS100-L-BLACK", "L", "BLACK", stockL),
						new ProductClient.ProductOption("TS100-M-WHITE", "M", "WHITE", 3)))));
	}

	@Test
	void anyContactIsAcceptedAndSendIsLogged() {
		subscribe("010-1234-5678");
		subscribe("anything@test");

		consumer.consumeStockEvent(restocked(5));

		assertThat(notificationRepository.findAll())
				.extracting(RestockNotification::getContact)
				.containsExactlyInAnyOrder("010-1234-5678", "anything@test");
		assertThat(notificationRepository.findAll())
				.allMatch(n -> n.getSimulated() && RestockNotification.RESULT_SENT.equals(n.getResult()));
	}

	@Test
	void manualModeDoesNotSendOnRestockButCanBeSentByButton() {
		statusController.saveSettings(new RestockStatusController.SettingRequest("MANUAL", 1, "ALL"));
		subscribe("a@example.com");

		consumer.consumeStockEvent(restocked(5));
		assertThat(notificationRepository.findAll()).isEmpty();

		stockL = 5;
		assertThat(statusOfL()).isEqualTo(RestockStatusService.STATUS_READY);

		assertThat(statusController.send("TS100-L-BLACK").get("sent")).isEqualTo(1);
		assertThat(statusOfL()).isEqualTo(RestockStatusService.STATUS_DONE);
		RestockNotification n = notificationRepository.findAll().get(0);
		assertThat(n.getChannel()).isEqualTo("EMAIL");
		assertThat(n.getSimulated()).isTrue();
	}

	@Test
	void autoModeRespectsMinimumStock() {
		statusController.saveSettings(new RestockStatusController.SettingRequest("AUTO", 5, "ALL"));
		subscribe("a@example.com");

		consumer.consumeStockEvent(restocked(3));
		assertThat(notificationRepository.findAll()).isEmpty();

		consumer.consumeStockEvent(restocked(6));
		assertThat(notificationRepository.findAll()).hasSize(1);
	}

	@Test
	void fifoTargetSendsOnlyAsManyAsStockInRequestOrder() {
		statusController.saveSettings(new RestockStatusController.SettingRequest("AUTO", 1, "FIFO"));
		subscribe("first@example.com");
		subscribe("second@example.com");
		subscribe("third@example.com");

		consumer.consumeStockEvent(restocked(2));

		assertThat(notificationRepository.findAll()).extracting(RestockNotification::getContact)
				.containsExactlyInAnyOrder("first@example.com", "second@example.com");
		assertThat(subscriptionRepository.findAllByOptionIdAndStatus("TS100-L-BLACK", SubscriptionStatus.WAITING))
				.extracting(RestockSubscription::getContact).containsExactly("third@example.com");
	}

	@Test
	void sendIsRejectedWhenStockIsZero() {
		subscribe("a@example.com");
		assertThatThrownBy(() -> statusController.send("TS100-L-BLACK"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void statusFollowsStockAndExpectedDate() {
		subscribe("a@example.com");
		subscribe("b@example.com");
		assertThat(statusOfL()).isEqualTo(RestockStatusService.STATUS_SOLD_OUT);

		statusController.savePlan("TS100-L-BLACK", new RestockStatusController.PlanRequest(LocalDate.now().plusDays(3)));
		var row = statusController.status().rows().get(0);
		assertThat(row.status()).isEqualTo(RestockStatusService.STATUS_WAITING);
		assertThat(row.expectedDate()).isNotNull();
		assertThat(row.subscriberCount()).isEqualTo(2);
		assertThat(row.currentStock()).isZero();
	}

	private String statusOfL() {
		return statusController.status().rows().stream()
				.filter(r -> r.optionId().equals("TS100-L-BLACK")).findFirst().orElseThrow().status();
	}

	private SagaEvent restocked(int quantity) {
		return new SagaEvent("StockRestocked", null, "TS100", "TS100-L-BLACK", quantity, null, "재입고");
	}

	private void subscribe(String contact) {
		alertController.subscribe(new RestockAlertController.SubscribeRequest("TS100-L-BLACK", "홍길동", contact));
	}
}
