package com.example.libbook;

/** 대출 신청 요청: 도서 ISBN, 신청자 이름, 연락처 */
public record LoanRequest(String isbn, String borrowerName, String contact) {
}
