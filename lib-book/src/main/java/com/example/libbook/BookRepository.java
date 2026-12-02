package com.example.libbook;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BookRepository extends JpaRepository<Book, String> {

    /** 서명·저자·출판사·ISBN 키워드 검색 (+ 분류 필터, 빈 값이면 전체) */
    @Query("""
            select b from Book b
            where (:keyword = '' or lower(b.title) like lower(concat('%', :keyword, '%'))
                   or lower(b.author) like lower(concat('%', :keyword, '%'))
                   or lower(b.publisher) like lower(concat('%', :keyword, '%'))
                   or b.isbn like concat('%', :keyword, '%'))
              and (:category = '' or b.category = :category)
            order by b.title asc
            """)
    List<Book> search(@Param("keyword") String keyword, @Param("category") String category);
}
