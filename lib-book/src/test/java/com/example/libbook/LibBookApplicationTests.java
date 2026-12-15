package com.example.libbook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class LibBookApplicationTests {

	@MockitoBean
	private KafkaTemplate<String, SagaEvent> kafkaTemplate;

	@Autowired
	private BookController bookController;

	@Autowired
	private BookSagaConsumer bookSagaConsumer;

	@Autowired
	private BookRepository bookRepository;

	@Autowired
	private SagaEventLogRepository sagaEventLogRepository;

	@BeforeEach
	void setUp() {
		sagaEventLogRepository.deleteAll();
		bookRepository.findAll().stream()
				.filter(b -> "희망도서".equals(b.getSource()))
				.forEach(bookRepository::delete);
	}

	@Test
	void searchFindsSeedBooksByTitleAuthorAndCategory() {
		assertThat(bookController.search("쿠버네티스", "")).extracting(Book::getTitle).containsExactly("쿠버네티스 첫걸음");
		assertThat(bookController.search("한유진", "")).extracting(Book::getTitle).containsExactly("바람이 머무는 도시");
		assertThat(bookController.search("", "기술과학")).hasSize(4);
		assertThat(bookController.search("", "")).hasSizeGreaterThanOrEqualTo(8);
	}

	@Test
	void searchFindsBooksBySubjectKeyword() {
		// 도서명에 '마케팅'이 없어도 주제 키워드로 찾는다
		assertThat(bookController.search("마케팅", "")).extracting(Book::getTitle)
				.contains("마케팅 원론 첫걸음", "브랜드는 어떻게 기억되는가", "소비자 심리 읽기", "카피라이팅 실전 노트")
				.doesNotContain("쿠버네티스 첫걸음");
		// 여러 단어는 모두 들어 있는 자료만
		assertThat(bookController.search("디지털 마케팅", "")).extracting(Book::getTitle)
				.containsExactly("데이터로 하는 디지털 마케팅");
	}

	@Test
	void purchasedBookIsShelvedInNewArrivalCorner() {
		bookSagaConsumer.consumePurchaseEvent(purchased("req-1", "979-11-0000001-7"));

		Book book = bookController.get("9791100000017");
		assertThat(book.getCopies()).isEqualTo(1);
		assertThat(book.getLocation()).isEqualTo(BookService.NEW_ARRIVAL_LOCATION);
		assertThat(book.getSource()).isEqualTo("희망도서");
		verify(kafkaTemplate).send(eq("lib-book-events"), eq("req-1"), argThat(e -> "BookShelved".equals(e.getEventType())));
	}

	@Test
	void purchasedBookAlreadyHeldAddsOneCopy() {
		int before = bookController.get("9788900000042").getCopies();

		bookSagaConsumer.consumePurchaseEvent(purchased("req-2", "9788900000042"));

		assertThat(bookController.get("9788900000042").getCopies()).isEqualTo(before + 1);
	}

	@Test
	void invalidIsbnPublishesShelveFailed() {
		bookSagaConsumer.consumePurchaseEvent(purchased("req-3", "12345"));

		assertThat(bookRepository.findById("12345")).isEmpty();
		verify(kafkaTemplate).send(eq("lib-book-events"), eq("req-3"), argThat(e -> "ShelveFailed".equals(e.getEventType())));
	}

	@Test
	void duplicateEventIsProcessedOnce() {
		SagaEvent event = purchased("req-4", "9791100000024");
		bookSagaConsumer.consumePurchaseEvent(event);
		bookSagaConsumer.consumePurchaseEvent(event);

		assertThat(bookController.get("9791100000024").getCopies()).isEqualTo(1);
		List<SagaEventLog> shelved = sagaEventLogRepository.findAll().stream()
				.filter(l -> "BookShelved".equals(l.getEventType())).toList();
		assertThat(shelved).hasSize(1);
	}

	private SagaEvent purchased(String requestId, String isbn) {
		return new SagaEvent("PurchaseCompleted", requestId, isbn, "클라우드 운영 실무", "강도현", "코드북스", 32000, null);
	}

}
