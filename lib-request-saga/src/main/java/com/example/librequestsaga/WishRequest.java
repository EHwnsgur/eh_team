package com.example.librequestsaga;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 희망도서 신청 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "wish_requests")
public class WishRequest {
    @Id
    private String requestId;
    private String isbn;
    private String title;
    private String author;
    private String publisher;
    private Integer price;
    private String applicantName;
    private String contact;
    @Column(length = 500)
    private String requestReason;
    @Enumerated(EnumType.STRING)
    private RequestStatus status;
    /** 반려·취소 사유 또는 입고 위치 */
    @Column(length = 300)
    private String statusReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
