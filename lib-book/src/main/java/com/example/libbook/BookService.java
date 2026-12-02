package com.example.libbook;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BookService {

    public static final String NEW_ARRIVAL_LOCATION = "1층 신착도서 코너";

    private final BookRepository bookRepository;

    @PostConstruct
    public void init() {
        // 기본 소장 도서 (이미 있으면 건너뜀)
        seed("9788900000011", "쿠버네티스 첫걸음", "김도윤", "한빛누리", 2024, "기술과학", "004.5-김25", "2층 디지털자료실", 3);
        seed("9788900000028", "스프링 부트 실전 가이드", "이서준", "코드북스", 2023, "기술과학", "005.1-이54", "2층 디지털자료실", 2);
        seed("9788900000035", "마이크로서비스 설계 패턴", "박하린", "코드북스", 2022, "기술과학", "005.1-박94", "2층 디지털자료실", 2);
        seed("9788900000042", "데이터베이스 기초", "정민호", "한빛누리", 2021, "기술과학", "005.7-정38", "2층 디지털자료실", 1);
        seed("9788900000059", "바람이 머무는 도시", "한유진", "솔빛문고", 2023, "문학", "813.7-한64", "1층 문학자료실", 4);
        seed("9788900000066", "조선의 하루", "윤재희", "역사마루", 2020, "역사", "911-윤22", "3층 인문자료실", 2);
        seed("9788900000073", "생각의 정리법", "최지안", "솔빛문고", 2022, "철학", "100-최79", "3층 인문자료실", 1);
        seed("9788900000080", "별을 그리는 과학", "서하늘", "과학별", 2024, "자연과학", "440-서92", "3층 과학자료실", 2);
    }

    @Transactional(readOnly = true)
    public List<Book> search(String keyword, String category) {
        return bookRepository.search(keyword == null ? "" : keyword.trim(), category == null ? "" : category.trim());
    }

    @Transactional(readOnly = true)
    public Optional<Book> find(String isbn) {
        return bookRepository.findById(normalizeIsbn(isbn));
    }

    /** 사서가 직접 소장 정보를 등록/수정 */
    @Transactional
    public Book save(Book book) {
        book.setIsbn(normalizeIsbn(book.getIsbn()));
        LocalDateTime now = LocalDateTime.now();
        Book existing = bookRepository.findById(book.getIsbn()).orElse(null);
        book.setCreatedAt(existing == null ? now : existing.getCreatedAt());
        book.setSource(existing == null ? "기본 소장" : existing.getSource());
        book.setUpdatedAt(now);
        return bookRepository.save(book);
    }

    /**
     * 희망도서 입고. 이미 있으면 1권 추가, 없으면 신착도서 코너에 새로 등록한다.
     * ISBN이 13자리 숫자가 아니면 등록할 수 없어 실패 → 구매 서비스가 구매를 취소(보상)한다.
     */
    @Transactional
    public Book shelve(SagaEvent event) {
        String isbn = normalizeIsbn(event.getIsbn());
        if (!isbn.matches("\\d{13}")) {
            throw new IllegalArgumentException("ISBN 형식 오류(13자리 숫자가 아님)로 소장 등록 불가");
        }
        LocalDateTime now = LocalDateTime.now();
        Book book = bookRepository.findById(isbn).orElse(null);
        if (book != null) {
            book.setCopies(book.getCopies() + 1);
            book.setUpdatedAt(now);
            return bookRepository.save(book);
        }
        return bookRepository.save(new Book(isbn, event.getTitle(), event.getAuthor(), event.getPublisher(),
                null, "신착", "신착-" + isbn.substring(9), NEW_ARRIVAL_LOCATION, 1, "희망도서", now, now));
    }

    public static String normalizeIsbn(String isbn) {
        return isbn == null ? "" : isbn.replace("-", "").replace(" ", "").trim();
    }

    private void seed(String isbn, String title, String author, String publisher, int year, String category,
                      String callNumber, String location, int copies) {
        if (bookRepository.existsById(isbn)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        bookRepository.save(new Book(isbn, title, author, publisher, year, category, callNumber, location,
                copies, "기본 소장", now, now));
    }
}
