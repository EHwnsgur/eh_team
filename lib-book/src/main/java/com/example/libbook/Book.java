package com.example.libbook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 소장 도서. ISBN(13자리) 하나에 소장 권수(copies)를 둔다. */
@Entity
@Table(name = "books")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Book {

    @Id
    @Column(name = "isbn", nullable = false, length = 20)
    private String isbn;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "author", length = 100)
    private String author;

    @Column(name = "publisher", length = 100)
    private String publisher;

    @Column(name = "pub_year")
    private Integer pubYear;

    /** 주제 분류 (KDC 대분류 이름) */
    @Column(name = "category", length = 30)
    private String category;
    /** 주제 키워드 (쉼표로 구분, 예: 마케팅, 브랜딩) */
    @Column(name = "keywords", length = 300)
    private String keywords;

    /** 청구기호 */
    @Column(name = "call_number", length = 50)
    private String callNumber;

    /** 소장 위치 (자료실) */
    @Column(name = "location", length = 50)
    private String location;

    @Column(name = "copies", nullable = false)
    private int copies;

    /** 입수 경로: 기본 소장 / 희망도서 */
    @Column(name = "source", length = 20)
    private String source;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
