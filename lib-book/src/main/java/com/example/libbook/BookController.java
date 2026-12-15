package com.example.libbook;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BookController {

    private final BookService bookService;
    private final SagaEventLogRepository sagaEventLogRepository;

    /** 도서 검색: q = 도서명/저자/출판사/ISBN, category = 분류 (둘 다 선택) */
    @GetMapping("/books")
    public List<Book> search(@RequestParam(defaultValue = "") String q,
                             @RequestParam(defaultValue = "") String category) {
        return bookService.search(q, category);
    }

    /** ISBN으로 소장 여부 조회 (희망도서 서비스가 신청 전에 호출) */
    @GetMapping("/books/{isbn}")
    public Book get(@PathVariable String isbn) {
        return bookService.find(isbn)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "book not found: " + isbn));
    }

    /** 사서: 소장 도서 등록 */
    @PostMapping("/books")
    public Book create(@RequestBody Book book) {
        if (BookService.normalizeIsbn(book.getIsbn()).isEmpty() || book.getTitle() == null || book.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "isbn, title are required");
        }
        if (bookService.find(book.getIsbn()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "already registered: " + book.getIsbn());
        }
        if (book.getCopies() < 1) {
            book.setCopies(1);
        }
        return bookService.save(book);
    }

    /** 사서: 소장 정보 수정 (위치, 청구기호, 권수 등) */
    @PutMapping("/books/{isbn}")
    public Book update(@PathVariable String isbn, @RequestBody Book book) {
        Book existing = get(isbn);
        book.setIsbn(existing.getIsbn());
        if (book.getCopies() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "copies must be >= 0");
        }
        if (book.getCopies() < existing.getReservedCount()) {
            // 대출 예약 중인 권수보다 적게 줄이면 예약을 지킬 수 없다
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "copies must be >= reserved loans (" + existing.getReservedCount() + ")");
        }
        return bookService.save(book);
    }

    @GetMapping("/events")
    public List<SagaEventLog> events() {
        return sagaEventLogRepository.findTop200ByOrderByCreatedAtDesc();
    }
}
