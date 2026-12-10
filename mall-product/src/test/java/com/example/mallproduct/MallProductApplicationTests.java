package com.example.mallproduct;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class MallProductApplicationTests {

	@MockitoBean
	private KafkaTemplate<String, SagaEvent> kafkaTemplate;

	@MockitoBean
	private OrderClient orderClient;

	@Autowired
	private DashboardController dashboardController;

	@Autowired
	private InventoryService inventoryService;

	@Autowired
	private StockSagaConsumer stockSagaConsumer;

	@Autowired
	private ProductController productController;

	@Autowired
	private InventoryRepository inventoryRepository;

	@Autowired
	private SagaEventLogRepository sagaEventLogRepository;

	@BeforeEach
	void setUp() {
		sagaEventLogRepository.deleteAll();
		setQuantity("TS100-M-BLACK", 10);
		setQuantity("TS100-L-BLACK", 0);
	}

	@Test
	void seedDataHasStockPerSizeAndColorOption() {
		List<ProductController.ProductResponse> products = productController.list();

		assertThat(products).hasSize(9);
		assertThat(products).extracting(ProductController.ProductResponse::productId)
				.contains("HD200", "JN300", "TS100", "JK800");
		ProductController.ProductResponse tshirt = products.stream()
				.filter(p -> p.productId().equals("TS100")).findFirst().orElseThrow();
		assertThat(tshirt.options()).hasSize(6);
		assertThat(tshirt.options()).extracting(ProductController.OptionResponse::optionId)
				.contains("TS100-M-BLACK", "TS100-L-WHITE");
	}

	@Test
	void orderCreatedReservesOptionStockAndPublishesStockReserved() {
		stockSagaConsumer.consumeOrderEvent(orderEvent("OrderCreated", "order-1", 3));

		assertThat(quantityOf("TS100-M-BLACK")).isEqualTo(7);
		verify(kafkaTemplate).send(eq("mall-stock-events"), eq("order-1"), argThat(e -> "StockReserved".equals(e.getEventType())));
	}

	@Test
	void orderCreatedWithInsufficientStockPublishesStockFailed() {
		setQuantity("TS100-M-BLACK", 2);

		stockSagaConsumer.consumeOrderEvent(orderEvent("OrderCreated", "order-2", 3));

		assertThat(quantityOf("TS100-M-BLACK")).isEqualTo(2);
		verify(kafkaTemplate).send(eq("mall-stock-events"), eq("order-2"), argThat(e -> "StockFailed".equals(e.getEventType())));
	}

	@Test
	void orderCancelledReleasesReservedStock() {
		stockSagaConsumer.consumeOrderEvent(orderEvent("OrderCreated", "order-3", 4));
		assertThat(quantityOf("TS100-M-BLACK")).isEqualTo(6);

		stockSagaConsumer.consumeOrderEvent(orderEvent("OrderCancelled", "order-3", 4));

		assertThat(quantityOf("TS100-M-BLACK")).isEqualTo(10);
		verify(kafkaTemplate).send(eq("mall-stock-events"), eq("order-3"), argThat(e -> "StockReleased".equals(e.getEventType())));
	}

	@Test
	void orderCancelledWithoutReservationDoesNotAddStock() {
		stockSagaConsumer.consumeOrderEvent(orderEvent("OrderCancelled", "order-4", 5));

		assertThat(quantityOf("TS100-M-BLACK")).isEqualTo(10);
		verify(kafkaTemplate, never()).send(any(), any(), argThat(e -> "StockReleased".equals(e.getEventType())));
	}

	@Test
	void restockOfSoldOutOptionPublishesStockRestocked() {
		inventoryService.restock("TS100-L-BLACK", 4);

		assertThat(quantityOf("TS100-L-BLACK")).isEqualTo(4);
		verify(kafkaTemplate).send(eq("mall-stock-events"), eq("TS100-L-BLACK"), argThat(e -> "StockRestocked".equals(e.getEventType())));
	}

	@Test
	void restockOfInStockOptionDoesNotPublishStockRestocked() {
		inventoryService.restock("TS100-M-BLACK", 5);

		assertThat(quantityOf("TS100-M-BLACK")).isEqualTo(15);
		verify(kafkaTemplate, never()).send(any(), any(), argThat(e -> "StockRestocked".equals(e.getEventType())));
	}

	@Test
	void uploadedImageIsStoredAndServed() {
		byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02, (byte) 0xFF, (byte) 0xD9};
		MockMultipartFile file = new MockMultipartFile("file", "ts100.jpg", "image/jpeg", jpeg);

		ProductController.ProductResponse response = productController.uploadImage("TS100", file);

		assertThat(response.imageVersion()).isNotNull();
		ResponseEntity<byte[]> image = productController.image("TS100");
		assertThat(image.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
		assertThat(image.getBody()).isEqualTo(jpeg);
	}

	@Test
	void nonImageUploadIsRejected() {
		MockMultipartFile file = new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes());

		assertThatThrownBy(() -> productController.uploadImage("TS100", file))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void reRegisteringProductKeepsItsImage() {
		productController.uploadImage("HD200",
				new MockMultipartFile("file", "hd.png", "image/png", new byte[] {1, 2, 3}));
		Long version = productController.get("HD200").imageVersion();

		productController.register(new ProductController.ProductRequest("HD200", "오버핏 후드 집업", "TOP", 39000, "",
				List.of(new ProductController.OptionRequest("M", "GRAY", 4))));

		assertThat(productController.get("HD200").imageVersion()).isEqualTo(version);
	}

	@Test
	void dashboardJoinsOrderStatsWithProductCategories() {
		org.mockito.Mockito.when(orderClient.getStats()).thenReturn(new OrderClient.OrderStats("now", 4, 1, 3, 0, 102000, 4,
				List.of(new OrderClient.ProductStat("TS100", 2, 3, 57000), new OrderClient.ProductStat("JN300", 1, 1, 45000)),
				List.of()));

		DashboardController.Dashboard d = dashboardController.dashboard();

		assertThat(d.orderError()).isNull();
		assertThat(d.orders().monthRevenue()).isEqualTo(102000);
		assertThat(d.categories()).extracting(DashboardController.CategoryStat::category)
				.containsExactly("TOP", "BOTTOM", "OUTER", "ETC");
		assertThat(d.categories().get(0).orders()).isEqualTo(2);     // TS100 → TOP
		assertThat(d.categories().get(1).amount()).isEqualTo(45000); // JN300 → BOTTOM
		assertThat(d.products().totalProducts()).isEqualTo(9);
		assertThat(d.products().soldOutOptions()).isGreaterThan(0);
	}

	@Test
	void dashboardStillShowsProductsWhenOrderServiceIsDown() {
		org.mockito.Mockito.when(orderClient.getStats())
				.thenThrow(new org.springframework.web.client.ResourceAccessException("connection refused"));

		DashboardController.Dashboard d = dashboardController.dashboard();

		assertThat(d.orders()).isNull();
		assertThat(d.orderError()).contains("주문 서비스");
		assertThat(d.products().totalProducts()).isEqualTo(9);
		assertThat(d.categories()).allMatch(c -> c.orders() == 0);
	}

	private SagaEvent orderEvent(String type, String orderId, int quantity) {
		return new SagaEvent(type, orderId, "TS100", "TS100-M-BLACK", quantity, 19000 * quantity, null);
	}

	private void setQuantity(String optionId, int quantity) {
		InventoryItem item = inventoryRepository.findById(optionId).orElseThrow();
		item.setQuantity(quantity);
		item.setUpdatedAt(LocalDateTime.now());
		inventoryRepository.save(item);
	}

	private int quantityOf(String optionId) {
		return inventoryRepository.findById(optionId).orElseThrow().getQuantity();
	}

}
