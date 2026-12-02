package com.example.librequestsaga;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RequestSagaService {

    private static final String SOURCE = "REQUEST_SERVICE";
    private static final EnumSet<RequestStatus> IN_PROGRESS =
            EnumSet.of(RequestStatus.REQUESTED, RequestStatus.APPROVED, RequestStatus.PURCHASED);

    private final WishRequestRepository requestRepository;
    private final NotificationRepository notificationRepository;
    private final SagaEventLogRepository sagaEventLogRepository;
    private final RequestProducer requestProducer;

    /** 1. 이용자 신청 (같은 ISBN으로 진행 중인 신청이 있으면 거절) */
    @Transactional
    public WishRequest submit(CreateRequest req) {
        String isbn = req.getIsbn().replace("-", "").replace(" ", "").trim();
        if (requestRepository.existsByIsbnAndStatusIn(isbn, IN_PROGRESS)) {
            throw new IllegalStateException("같은 도서의 희망도서 신청이 이미 진행 중입니다.");
        }
        LocalDateTime now = LocalDateTime.now();
        WishRequest request = new WishRequest(UUID.randomUUID().toString(), isbn, req.getTitle().trim(),
                req.getAuthor(), req.getPublisher(), req.getPrice() == null ? 0 : req.getPrice(),
                req.getApplicantName().trim(), req.getContact().trim(), req.getReason(),
                RequestStatus.REQUESTED, null, now, now);
        requestRepository.save(request);
        logEvent(toEvent(request, "RequestCreated", null));
        return request;
    }

    /** 2. 사서 승인 → RequestApproved 발행 (구매 서비스가 구독) */
    @Transactional
    public WishRequest approve(String requestId) {
        WishRequest request = findOrThrow(requestId);
        requireStatus(request, RequestStatus.REQUESTED);
        changeStatus(request, RequestStatus.APPROVED, null);

        SagaEvent event = toEvent(request, "RequestApproved", null);
        logEvent(event);
        requestProducer.publish(event);
        return request;
    }

    /** 사서 반려 (Saga 시작 전이라 보상 없음) */
    @Transactional
    public WishRequest reject(String requestId, String reason) {
        WishRequest request = findOrThrow(requestId);
        requireStatus(request, RequestStatus.REQUESTED);
        changeStatus(request, RequestStatus.REJECTED, reason == null || reason.isBlank() ? "사서 반려" : reason);
        logEvent(toEvent(request, "RequestRejected", request.getStatusReason()));
        return request;
    }

    /** 3. 구매 완료 */
    @Transactional
    public void markPurchased(String requestId) {
        WishRequest request = requestRepository.findById(requestId).orElse(null);
        if (request == null || request.getStatus() != RequestStatus.APPROVED) {
            return;
        }
        changeStatus(request, RequestStatus.PURCHASED, null);
    }

    /** 보상: 구매 실패/구매 취소 → 승인을 취소하고 신청을 CANCELLED로 되돌린다 */
    @Transactional
    public void cancel(String requestId, String reason) {
        WishRequest request = requestRepository.findById(requestId).orElse(null);
        if (request == null || (request.getStatus() != RequestStatus.APPROVED && request.getStatus() != RequestStatus.PURCHASED)) {
            return;
        }
        changeStatus(request, RequestStatus.CANCELLED, reason);
        logEvent(toEvent(request, "RequestCancelled", reason));
    }

    /** 4. 입고 완료 → 5. 신청자 알림 */
    @Transactional
    public void markShelvedAndNotify(String requestId, String location) {
        WishRequest request = requestRepository.findById(requestId).orElse(null);
        if (request == null || request.getStatus() != RequestStatus.PURCHASED) {
            return;
        }
        changeStatus(request, RequestStatus.SHELVED, location);

        String message = String.format("[도서관 알림] %s님, 신청하신 희망도서 「%s」가 입고되었습니다. 위치: %s",
                request.getApplicantName(), request.getTitle(), location);
        notificationRepository.save(new Notification(null, request.getRequestId(), request.getApplicantName(),
                request.getContact(), message, LocalDateTime.now()));
        log.info("[REQUEST] notice sent to {} : {}", request.getContact(), message);

        changeStatus(request, RequestStatus.NOTIFIED, location);
        logEvent(toEvent(request, "NoticeSent", location));
    }

    public void logIncoming(String source, SagaEvent event) {
        sagaEventLogRepository.save(SagaEventLog.of(source, event));
    }

    public boolean isDuplicate(SagaEvent event) {
        return event.getEventId() != null && sagaEventLogRepository.existsByEventId(event.getEventId());
    }

    public List<WishRequest> findAll() {
        return requestRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<Notification> findNotifications() {
        return notificationRepository.findTop200ByOrderBySentAtDesc();
    }

    public List<SagaEventLog> findEvents() {
        return sagaEventLogRepository.findTop200ByOrderByCreatedAtDesc();
    }

    private WishRequest findOrThrow(String requestId) {
        return requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("request not found: " + requestId));
    }

    private void requireStatus(WishRequest request, RequestStatus expected) {
        if (request.getStatus() != expected) {
            throw new IllegalStateException("현재 상태(" + request.getStatus() + ")에서는 처리할 수 없습니다.");
        }
    }

    private void changeStatus(WishRequest request, RequestStatus status, String reason) {
        request.setStatus(status);
        request.setStatusReason(reason);
        request.setUpdatedAt(LocalDateTime.now());
        requestRepository.save(request);
    }

    private SagaEvent toEvent(WishRequest r, String type, String reason) {
        return new SagaEvent(type, r.getRequestId(), r.getIsbn(), r.getTitle(), r.getAuthor(),
                r.getPublisher(), r.getPrice(), reason);
    }

    private void logEvent(SagaEvent event) {
        sagaEventLogRepository.save(SagaEventLog.of(SOURCE, event));
    }
}
