package com.example.librequestsaga;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

/**
 * 도서 서비스(lib-book) 동기 호출. 신청 전 소장 여부 확인과 화면용 검색에만 사용한다.
 * 입고(소장 등록)는 Kafka 이벤트로만 처리한다.
 */
@Component
public class BookClient {

    private final RestClient bookRestClient;

    public BookClient(RestClient bookRestClient) {
        this.bookRestClient = bookRestClient;
    }

    public Optional<BookResponse> findByIsbn(String isbn) {
        try {
            return Optional.ofNullable(bookRestClient.get()
                    .uri("/api/books/{isbn}", isbn)
                    .retrieve()
                    .body(BookResponse.class));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    public List<BookResponse> search(String keyword) {
        return bookRestClient.get()
                .uri(uriBuilder -> uriBuilder.path("/api/books").queryParam("q", keyword).build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<BookResponse>>() {});
    }

    public record BookResponse(String isbn, String title, String author, String publisher, Integer pubYear,
                               String category, String callNumber, String location, int copies, String source) {
    }
}
