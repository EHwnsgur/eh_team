package com.example.libbook;

import org.springframework.data.jpa.repository.JpaRepository;

/** 키워드 검색은 BookService.search에서 도서명·저자·출판사·ISBN·분류·주제 키워드를 함께 본다 */
public interface BookRepository extends JpaRepository<Book, String> {
}
