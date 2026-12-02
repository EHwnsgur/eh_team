package com.example.libpurchasesaga;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class PurchaseService {

    private final PurchaseRepository purchaseRepository;
    private final int perBookLimit;
    private final int totalBudget;

    public PurchaseService(PurchaseRepository purchaseRepository,
                           @Value("${app.purchase.per-book-limit:50000}") int perBookLimit,
                           @Value("${app.purchase.total-budget:200000}") int totalBudget) {
        this.purchaseRepository = purchaseRepository;
        this.perBookLimit = perBookLimit;
        this.totalBudget = totalBudget;
    }

    /**
     * 승인된 희망도서 구매. 1권 한도를 넘거나 남은 예산이 부족하면 실패 사유를 던진다.
     */
    @Transactional
    public Purchase purchase(SagaEvent event) {
        int price = event.getPrice() == null ? 0 : event.getPrice();
        if (price > perBookLimit) {
            throw new IllegalStateException(String.format("1권 구매 한도(%,d원) 초과", perBookLimit));
        }
        long remaining = totalBudget - purchaseRepository.sumPurchased();
        if (price > remaining) {
            throw new IllegalStateException(String.format("도서 구입 예산 부족 (남은 예산 %,d원)", remaining));
        }
        return purchaseRepository.save(new Purchase(event.getRequestId(), event.getIsbn(), event.getTitle(),
                price, PurchaseStatus.PURCHASED, null, LocalDateTime.now(), null));
    }

    /** 보상 트랜잭션: 입고에 실패한 구매를 취소하고 예산을 되돌린다. 취소된 경우 true */
    @Transactional
    public boolean cancel(String requestId, String reason) {
        Purchase purchase = purchaseRepository.findById(requestId).orElse(null);
        if (purchase == null || purchase.getStatus() == PurchaseStatus.CANCELLED) {
            return false;
        }
        purchase.setStatus(PurchaseStatus.CANCELLED);
        purchase.setReason(reason);
        purchase.setCancelledAt(LocalDateTime.now());
        purchaseRepository.save(purchase);
        return true;
    }

    @Transactional(readOnly = true)
    public List<Purchase> findAll() {
        return purchaseRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Budget budget() {
        long used = purchaseRepository.sumPurchased();
        return new Budget(totalBudget, used, totalBudget - used, perBookLimit);
    }

    public record Budget(long total, long used, long remaining, long perBookLimit) {
    }
}
