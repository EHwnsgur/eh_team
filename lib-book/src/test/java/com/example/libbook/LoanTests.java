package com.example.libbook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class LoanTests {

	// 「데이터베이스 기초」는 기본 소장 1권
	private static final String ONE_COPY = "9788900000042";
	// 「쿠버네티스 첫걸음」은 기본 소장 3권
	private static final String THREE_COPIES = "9788900000011";

	@MockitoBean
	private KafkaTemplate<String, SagaEvent> kafkaTemplate;

	@Autowired
	private LoanController loanController;

	@Autowired
	private BookController bookController;

	@Autowired
	private LoanRepository loanRepository;

	@Autowired
	private BookRepository bookRepository;

	@BeforeEach
	void setUp() {
		loanRepository.deleteAll();
		// 다른 테스트가 입고로 권수를 늘렸을 수 있으므로 권수를 고정
		setCopies(ONE_COPY, 1);
		setCopies(THREE_COPIES, 3);
	}

	private void setCopies(String isbn, int copies) {
		Book book = bookRepository.findById(isbn).orElseThrow();
		book.setCopies(copies);
		bookRepository.save(book);
	}

	@Test
	void reserveLowersAvailableCopiesAndCancelRestoresThem() {
		Loan loan = loanController.reserve(new LoanRequest(THREE_COPIES, "홍길동", "hong@example.com"));

		assertThat(loan.getStatus()).isEqualTo(LoanStatus.RESERVED);
		assertThat(loan.getTitle()).isEqualTo("쿠버네티스 첫걸음");
		Book book = bookController.get(THREE_COPIES);
		assertThat(book.getCopies()).isEqualTo(3);
		assertThat(book.getReservedCount()).isEqualTo(1);
		assertThat(bookController.search("쿠버네티스", "")).first()
				.extracting(Book::getReservedCount).isEqualTo(1L);

		Loan cancelled = loanController.cancel(loan.getLoanId());
		assertThat(cancelled.getStatus()).isEqualTo(LoanStatus.CANCELLED);
		assertThat(cancelled.getCancelledAt()).isNotNull();
		assertThat(bookController.get(THREE_COPIES).getReservedCount()).isZero();
		assertThat(loanController.list()).hasSize(1);
	}

	@Test
	void cannotReserveWhenNoCopiesAreLeft() {
		loanController.reserve(new LoanRequest(ONE_COPY, "홍길동", "010-1111-2222"));

		assertThatThrownBy(() -> loanController.reserve(new LoanRequest(ONE_COPY, "김철수", "010-3333-4444")))
				.isInstanceOf(ResponseStatusException.class)
				.extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
	}

	@Test
	void cancelTwiceIsConflictAndMissingInputIsBadRequest() {
		Loan loan = loanController.reserve(new LoanRequest(THREE_COPIES, "홍길동", "hong@example.com"));
		loanController.cancel(loan.getLoanId());

		assertThatThrownBy(() -> loanController.cancel(loan.getLoanId()))
				.extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThatThrownBy(() -> loanController.reserve(new LoanRequest(THREE_COPIES, " ", "hong@example.com")))
				.extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThatThrownBy(() -> loanController.reserve(new LoanRequest("9780000000000", "홍길동", "hong@example.com")))
				.extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void librarianCannotLowerCopiesBelowReservedLoans() {
		loanController.reserve(new LoanRequest(ONE_COPY, "홍길동", "hong@example.com"));
		Book edit = bookController.get(ONE_COPY);
		edit.setCopies(0);

		assertThatThrownBy(() -> bookController.update(ONE_COPY, edit))
				.extracting(e -> ((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
	}
}
