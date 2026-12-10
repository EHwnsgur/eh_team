package com.example.mallordersaga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 2026-12-10(목) 12:00 기준: 이번 달 = 12/1~, 이번 주 = 12/7(월)~12/13(일) */
class OrderStatsServiceTest {

    private final ZoneId seoul = ZoneId.of("Asia/Seoul");
    private final Clock clock = Clock.fixed(ZonedDateTime.of(2026, 12, 10, 12, 0, 0, 0, seoul).toInstant(), seoul);
    private final OrderRepository repository = mock(OrderRepository.class);
    private final OrderStatsService service = new OrderStatsService(repository, clock);

    @Test
    void monthAndWeekStatsCountOnlyTheRightOrders() {
        when(repository.findAllByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(
                order("TS100", 2, 38000, OrderStatus.COMPLETED, LocalDateTime.of(2026, 12, 10, 9, 0)),
                order("TS100", 1, 19000, OrderStatus.COMPLETED, LocalDateTime.of(2026, 12, 8, 15, 0)),
                order("JN300", 1, 45000, OrderStatus.COMPLETED, LocalDateTime.of(2026, 12, 2, 10, 0)),
                order("HD200", 2, 78000, OrderStatus.CANCELLED, LocalDateTime.of(2026, 12, 10, 10, 0)),
                order("SH400", 1, 32000, OrderStatus.STOCK_RESERVED, LocalDateTime.of(2026, 12, 10, 11, 0))
        ));

        OrderStatsService.OrderStats stats = service.stats();

        assertThat(stats.monthOrders()).isEqualTo(5);
        assertThat(stats.monthCompleted()).isEqualTo(3);
        assertThat(stats.monthCancelled()).isEqualTo(1);
        assertThat(stats.monthInProgress()).isEqualTo(1);
        assertThat(stats.monthRevenue()).isEqualTo(38000 + 19000 + 45000);
        assertThat(stats.monthQuantity()).isEqualTo(4);
        assertThat(stats.byProduct()).extracting(OrderStatsService.ProductStat::productId)
                .containsExactlyInAnyOrder("TS100", "JN300");
        assertThat(stats.byProduct()).filteredOn(p -> p.productId().equals("TS100")).singleElement()
                .satisfies(p -> assertThat(p.orders()).isEqualTo(2));

        assertThat(stats.weekly()).hasSize(7);
        assertThat(stats.weekly().get(0).date()).isEqualTo("2026-12-07");
        assertThat(stats.weekly().get(1).amount()).isEqualTo(19000);   // 12/8
        assertThat(stats.weekly().get(3).amount()).isEqualTo(38000);   // 12/10, 취소·진행 중 제외
        assertThat(stats.weekly().get(3).orders()).isEqualTo(1);
        assertThat(stats.weekly().get(6).orders()).isZero();           // 12/13 (미래)
    }

    private Order order(String productId, int qty, int amount, OrderStatus status, LocalDateTime at) {
        return new Order(java.util.UUID.randomUUID().toString(), productId, productId + "-M-BLACK", "상품", "M", "BLACK",
                qty, amount, status, null, at);
    }
}
