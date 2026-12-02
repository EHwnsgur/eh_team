package com.example.librequestsaga;

/**
 * 희망도서 신청 상태.
 * 정상: REQUESTED → APPROVED → PURCHASED → SHELVED → NOTIFIED
 * 반려: REQUESTED → REJECTED (사서)
 * 보상: APPROVED/PURCHASED → CANCELLED (구매 실패 또는 입고 실패로 승인 취소)
 */
public enum RequestStatus {
    REQUESTED,
    APPROVED,
    PURCHASED,
    SHELVED,
    NOTIFIED,
    REJECTED,
    CANCELLED
}
