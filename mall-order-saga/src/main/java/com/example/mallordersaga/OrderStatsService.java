package com.example.mallordersaga;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 관리자 대시보드용 주문 통계. 주문 서비스는 자기 DB(주문)만 집계하고,
 * 카테고리 같은 상품 정보는 상품 서비스가 productId로 붙인다.
 */
@Service
@RequiredArgsConstructor
public class OrderStatsService {

    private final OrderRepository orderRepository;
    private final Clock clock;

    public OrderStats stats() {
        LocalDate today = LocalDate.now(clock);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate from = monthStart.isBefore(weekStart) ? monthStart : weekStart;

        List<Order> orders = orderRepository.findAllByCreatedAtGreaterThanEqual(from.atStartOfDay());

        // 이번 달 거래 현황
        int total = 0, cancelled = 0, completed = 0, inProgress = 0;
        long revenue = 0;
        int quantity = 0;
        Map<String, ProductStat> byProduct = new LinkedHashMap<>();
        for (Order o : orders) {
            if (o.getCreatedAt() == null || o.getCreatedAt().toLocalDate().isBefore(monthStart)) {
                continue;
            }
            total++;
            switch (o.getStatus()) {
                case CANCELLED -> cancelled++;
                case COMPLETED -> {
                    completed++;
                    revenue += o.getAmount();
                    quantity += o.getQuantity();
                    byProduct.merge(o.getProductId(), new ProductStat(o.getProductId(), 1, o.getQuantity(), o.getAmount()),
                            ProductStat::plus);
                }
                default -> inProgress++;
            }
        }

        // 이번 주(월~일) 일별 확정 주문
        List<DailyStat> weekly = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = weekStart.plusDays(i);
            int dayOrders = 0, dayQuantity = 0;
            long dayAmount = 0;
            for (Order o : orders) {
                if (o.getStatus() == OrderStatus.COMPLETED && o.getCreatedAt() != null
                        && o.getCreatedAt().toLocalDate().equals(day)) {
                    dayOrders++;
                    dayQuantity += o.getQuantity();
                    dayAmount += o.getAmount();
                }
            }
            weekly.add(new DailyStat(day.toString(), dayOrders, dayQuantity, dayAmount));
        }

        return new OrderStats(LocalDateTime.now(clock).toString(), total, cancelled, completed, inProgress,
                revenue, quantity, new ArrayList<>(byProduct.values()), weekly);
    }

    /** 이번 달 기준. revenue·quantity·byProduct는 결제까지 끝난(COMPLETED) 주문만 */
    public record OrderStats(String generatedAt, int monthOrders, int monthCancelled, int monthCompleted,
                             int monthInProgress, long monthRevenue, int monthQuantity,
                             List<ProductStat> byProduct, List<DailyStat> weekly) {
    }

    public record ProductStat(String productId, int orders, int quantity, long amount) {
        ProductStat plus(ProductStat other) {
            return new ProductStat(productId, orders + other.orders, quantity + other.quantity, amount + other.amount);
        }
    }

    public record DailyStat(String date, int orders, int quantity, long amount) {
    }
}
