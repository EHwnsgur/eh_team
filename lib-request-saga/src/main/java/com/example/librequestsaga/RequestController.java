package com.example.librequestsaga;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/requests")
@RequiredArgsConstructor
public class RequestController {

    private final RequestSagaService requestSagaService;
    private final BookClient bookClient;

    /** 이용자: 희망도서 신청. 이미 소장 중인 도서는 신청할 수 없다. */
    @PostMapping
    public WishRequest create(@RequestBody CreateRequest request) {
        if (isBlank(request.getIsbn()) || isBlank(request.getTitle())
                || isBlank(request.getApplicantName()) || isBlank(request.getContact())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "isbn, title, applicantName, contact are required");
        }
        if (request.getPrice() == null || request.getPrice() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "price must be >= 0");
        }
        try {
            bookClient.findByIsbn(request.getIsbn()).ifPresent(book -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "이미 소장 중인 도서입니다: " + book.location() + " " + book.callNumber());
            });
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Book service call failed", ex);
        }
        try {
            return requestSagaService.submit(request);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
    }

    @GetMapping
    public List<WishRequest> list() {
        return requestSagaService.findAll();
    }

    /** 사서: 승인 → Saga 시작 */
    @PostMapping("/{requestId}/approve")
    public WishRequest approve(@PathVariable String requestId) {
        return handle(() -> requestSagaService.approve(requestId));
    }

    /** 사서: 반려 */
    @PostMapping("/{requestId}/reject")
    public WishRequest reject(@PathVariable String requestId, @RequestBody(required = false) Map<String, String> body) {
        return handle(() -> requestSagaService.reject(requestId, body == null ? null : body.get("reason")));
    }

    @GetMapping("/notifications")
    public List<Notification> notifications() {
        return requestSagaService.findNotifications();
    }

    @GetMapping("/events")
    public List<SagaEventLog> events() {
        return requestSagaService.findEvents();
    }

    /** 화면용: 신청 전에 소장 도서 검색 */
    @GetMapping("/books")
    public List<BookClient.BookResponse> searchBooks(@RequestParam(defaultValue = "") String q) {
        try {
            return bookClient.search(q);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Book service call failed", ex);
        }
    }

    private WishRequest handle(java.util.function.Supplier<WishRequest> action) {
        try {
            return action.get();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
