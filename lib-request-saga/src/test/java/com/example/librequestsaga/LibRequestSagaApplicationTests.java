package com.example.librequestsaga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class LibRequestSagaApplicationTests {

	@MockitoBean
	private KafkaTemplate<String, SagaEvent> kafkaTemplate;

	@MockitoBean
	private BookClient bookClient;

	@Autowired
	private RequestController requestController;

	@Autowired
	private RequestSagaConsumer consumer;

	@Autowired
	private WishRequestRepository requestRepository;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private SagaEventLogRepository sagaEventLogRepository;

	@BeforeEach
	void setUp() {
		requestRepository.deleteAll();
		notificationRepository.deleteAll();
		sagaEventLogRepository.deleteAll();
		when(bookClient.findByIsbn(anyString())).thenReturn(Optional.empty());
	}

	@Test
	void submitCreatesRequestedWishRequest() {
		WishRequest r = submit("9791100000017");

		assertThat(r.getStatus()).isEqualTo(RequestStatus.REQUESTED);
		assertThat(r.getIsbn()).isEqualTo("9791100000017");
	}

	@Test
	void alreadyHeldBookCannotBeRequested() {
		when(bookClient.findByIsbn("9788900000011")).thenReturn(Optional.of(new BookClient.BookResponse(
				"9788900000011", "쿠버네티스 첫걸음", "김도윤", "한빛누리", 2024, "기술과학", "004.5-김25", "2층 디지털자료실", 3, "기본 소장")));

		assertThatThrownBy(() -> submit("9788900000011"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void sameBookCannotBeRequestedTwiceWhileInProgress() {
		submit("9791100000017");

		assertThatThrownBy(() -> submit("979-11-0000001-7")).isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void fullWorkflowEndsWithNotification() {
		WishRequest r = submit("9791100000017");

		requestController.approve(r.getRequestId());
		assertThat(statusOf(r)).isEqualTo(RequestStatus.APPROVED);
		verify(kafkaTemplate).send(eq("lib-request-events"), eq(r.getRequestId()),
				argThat(e -> "RequestApproved".equals(e.getEventType())));

		consumer.consumePurchaseEvent(event("PurchaseCompleted", r, null));
		assertThat(statusOf(r)).isEqualTo(RequestStatus.PURCHASED);

		consumer.consumeBookEvent(event("BookShelved", r, "1층 신착도서 코너 · 신착-00017"));
		assertThat(statusOf(r)).isEqualTo(RequestStatus.NOTIFIED);
		assertThat(notificationRepository.findAll()).singleElement()
				.satisfies(n -> assertThat(n.getMessage()).contains("클라우드 운영 실무", "신착도서 코너"));
	}

	@Test
	void purchaseFailedCancelsApproval() {
		WishRequest r = submit("9791100000017");
		requestController.approve(r.getRequestId());

		consumer.consumePurchaseEvent(event("PurchaseFailed", r, "1권 구매 한도(50,000원) 초과"));

		WishRequest saved = requestRepository.findById(r.getRequestId()).orElseThrow();
		assertThat(saved.getStatus()).isEqualTo(RequestStatus.CANCELLED);
		assertThat(saved.getStatusReason()).startsWith("구매 실패");
	}

	@Test
	void purchaseCancelledAfterShelveFailureCancelsRequest() {
		WishRequest r = submit("12345");
		requestController.approve(r.getRequestId());
		consumer.consumePurchaseEvent(event("PurchaseCompleted", r, null));

		consumer.consumeBookEvent(event("ShelveFailed", r, "ISBN 형식 오류"));
		assertThat(statusOf(r)).isEqualTo(RequestStatus.PURCHASED);

		consumer.consumePurchaseEvent(event("PurchaseCancelled", r, "입고 실패로 구매 취소: ISBN 형식 오류"));
		assertThat(statusOf(r)).isEqualTo(RequestStatus.CANCELLED);
		assertThat(notificationRepository.findAll()).isEmpty();
	}

	@Test
	void librarianCanRejectButNotApproveAfterwards() {
		WishRequest r = submit("9791100000017");

		requestController.reject(r.getRequestId(), java.util.Map.of("reason", "유사 자료 소장"));

		assertThat(statusOf(r)).isEqualTo(RequestStatus.REJECTED);
		assertThatThrownBy(() -> requestController.approve(r.getRequestId())).isInstanceOf(ResponseStatusException.class);
		verify(kafkaTemplate, org.mockito.Mockito.never()).send(any(), any(), any());
	}

	private WishRequest submit(String isbn) {
		CreateRequest req = new CreateRequest();
		req.setIsbn(isbn);
		req.setTitle("클라우드 운영 실무");
		req.setAuthor("강도현");
		req.setPublisher("코드북스");
		req.setPrice(32000);
		req.setApplicantName("홍길동");
		req.setContact("010-1234-5678");
		req.setReason("수업 참고자료");
		return requestController.create(req);
	}

	private SagaEvent event(String type, WishRequest r, String reason) {
		return new SagaEvent(type, r.getRequestId(), r.getIsbn(), r.getTitle(), r.getAuthor(), r.getPublisher(), r.getPrice(), reason);
	}

	private RequestStatus statusOf(WishRequest r) {
		return requestRepository.findById(r.getRequestId()).orElseThrow().getStatus();
	}

}
