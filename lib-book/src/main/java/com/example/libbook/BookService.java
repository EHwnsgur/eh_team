package com.example.libbook;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class BookService {

    public static final String NEW_ARRIVAL_LOCATION = "1층 신착도서 코너";

    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;

    @PostConstruct
    public void init() {
        // 기본 소장 도서 (이미 있으면 건너뜀)
        seed("9788900000011", "쿠버네티스 첫걸음", "김도윤", "한빛누리", 2024, "기술과학", "004.5-김25", "2층 디지털자료실", 3,
                "쿠버네티스, 컨테이너, 도커, 클라우드, 데브옵스");
        seed("9788900000028", "스프링 부트 실전 가이드", "이서준", "코드북스", 2023, "기술과학", "005.1-이54", "2층 디지털자료실", 2,
                "스프링, 자바, 백엔드, 웹 개발");
        seed("9788900000035", "마이크로서비스 설계 패턴", "박하린", "코드북스", 2022, "기술과학", "005.1-박94", "2층 디지털자료실", 2,
                "마이크로서비스, MSA, 사가, 아키텍처, 백엔드");
        seed("9788900000042", "데이터베이스 기초", "정민호", "한빛누리", 2021, "기술과학", "005.7-정38", "2층 디지털자료실", 1,
                "데이터베이스, SQL, MySQL, 데이터 모델링");
        seed("9788900000059", "바람이 머무는 도시", "한유진", "솔빛문고", 2023, "문학", "813.7-한64", "1층 문학자료실", 4,
                "소설, 한국 소설, 장편소설");
        seed("9788900000066", "조선의 하루", "윤재희", "역사마루", 2020, "역사", "911-윤22", "3층 인문자료실", 2,
                "조선, 한국사, 생활사");
        seed("9788900000073", "생각의 정리법", "최지안", "솔빛문고", 2022, "철학", "100-최79", "3층 인문자료실", 1,
                "사고법, 글쓰기, 자기계발");
        seed("9788900000080", "별을 그리는 과학", "서하늘", "과학별", 2024, "자연과학", "440-서92", "3층 과학자료실", 2,
                "천문학, 우주, 별, 과학 교양");
        seed("9788900000097", "마케팅 원론 첫걸음", "오세린", "비즈온", 2023, "사회과학", "325.5-오54", "3층 사회과학자료실", 3,
                "마케팅, 시장조사, 4P, 소비자");
        seed("9788900000103", "브랜드는 어떻게 기억되는가", "강도현", "비즈온", 2022, "사회과학", "325.57-강24", "3층 사회과학자료실", 2,
                "마케팅, 브랜딩, 브랜드 전략");
        seed("9788900000110", "데이터로 하는 디지털 마케팅", "임수아", "코드북스", 2024, "사회과학", "325.5-임56", "3층 사회과학자료실", 2,
                "마케팅, 디지털 마케팅, 퍼포먼스 마케팅, 데이터 분석, SNS");
        seed("9788900000127", "소비자 심리 읽기", "문가온", "솔빛문고", 2021, "사회과학", "325.5-문11", "3층 사회과학자료실", 1,
                "마케팅, 소비자 행동, 심리학");
        seed("9788900000134", "카피라이팅 실전 노트", "배지후", "한빛누리", 2023, "사회과학", "326.1-배79", "3층 사회과학자료실", 2,
                "광고, 카피라이팅, 마케팅, 글쓰기");
        seed("9788900000141", "스타트업 경영 입문", "홍예준", "비즈온", 2024, "사회과학", "325-홍64", "3층 사회과학자료실", 2,
                "경영, 창업, 스타트업, 사업계획");
    }

    /**
     * 키워드 검색. 도서명·저자·출판사·ISBN·분류·주제 키워드에서 찾는다.
     * 띄어 쓴 여러 단어는 모두 들어 있는 자료만 (예: "디지털 마케팅").
     */
    @Transactional(readOnly = true)
    public List<Book> search(String keyword, String category) {
        String cat = category == null ? "" : category.trim();
        List<String> terms = keyword == null || keyword.isBlank() ? List.of()
                : Arrays.stream(keyword.trim().toLowerCase(Locale.ROOT).split("\\s+")).toList();
        Map<String, Long> reserved = loanRepository.findAllByStatus(LoanStatus.RESERVED).stream()
                .collect(Collectors.groupingBy(Loan::getIsbn, Collectors.counting()));
        return bookRepository.findAll().stream()
                .filter(b -> cat.isEmpty() || cat.equals(b.getCategory()))
                .filter(b -> terms.stream().allMatch(t -> searchText(b).contains(t)))
                .peek(b -> b.setReservedCount(reserved.getOrDefault(b.getIsbn(), 0L)))
                .sorted(Comparator.comparing(Book::getTitle))
                .toList();
    }

    private static String searchText(Book b) {
        return String.join(" ", Stream.of(b.getTitle(), b.getAuthor(), b.getPublisher(), b.getIsbn(),
                        b.getCategory(), b.getKeywords())
                .filter(Objects::nonNull).toList()).toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public Optional<Book> find(String isbn) {
        Optional<Book> book = bookRepository.findById(normalizeIsbn(isbn));
        book.ifPresent(b -> b.setReservedCount(reservedCount(b.getIsbn())));
        return book;
    }

    /** 대출 예약 중인 권수 */
    @Transactional(readOnly = true)
    public long reservedCount(String isbn) {
        return loanRepository.countByIsbnAndStatus(normalizeIsbn(isbn), LoanStatus.RESERVED);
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
                null, "신착", null, "신착-" + isbn.substring(9), NEW_ARRIVAL_LOCATION, 1, "희망도서", now, now));
    }

    public static String normalizeIsbn(String isbn) {
        return isbn == null ? "" : isbn.replace("-", "").replace(" ", "").trim();
    }

    /** 기본 소장 도서 등록. 이미 있으면 비어 있는 주제 키워드만 채운다 (키워드 추가 전에 만든 DB용) */
    private void seed(String isbn, String title, String author, String publisher, int year, String category,
                      String callNumber, String location, int copies, String keywords) {
        Book existing = bookRepository.findById(isbn).orElse(null);
        if (existing != null) {
            if (existing.getKeywords() == null || existing.getKeywords().isBlank()) {
                existing.setKeywords(keywords);
                bookRepository.save(existing);
            }
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        bookRepository.save(new Book(isbn, title, author, publisher, year, category, keywords, callNumber, location,
                copies, "기본 소장", now, now));
    }
}
