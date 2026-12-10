package com.example.mallproduct;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * 주문 서비스(mall-order-saga) 동기 호출. 관리자 대시보드의 주문 통계 조회에만 사용한다.
 */
@Component
public class OrderClient {

    private final RestClient orderRestClient;

    public OrderClient(RestClient orderRestClient) {
        this.orderRestClient = orderRestClient;
    }

    public OrderStats getStats() {
        return orderRestClient.get()
                .uri("/orders/stats")
                .retrieve()
                .body(OrderStats.class);
    }

    public record OrderStats(String generatedAt, int monthOrders, int monthCancelled, int monthCompleted,
                             int monthInProgress, long monthRevenue, int monthQuantity,
                             List<ProductStat> byProduct, List<DailyStat> weekly) {
    }

    public record ProductStat(String productId, int orders, int quantity, long amount) {
    }

    public record DailyStat(String date, int orders, int quantity, long amount) {
    }
}
