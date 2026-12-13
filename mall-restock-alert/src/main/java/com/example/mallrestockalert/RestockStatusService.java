package com.example.mallrestockalert;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 상품별(옵션별) 재입고 알림 현황.
 * 신청 기록(알림 DB)과 현재 재고(상품 서비스 호출)를 옵션 단위로 합친다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RestockStatusService {

    public static final String STATUS_SOLD_OUT = "SOLD_OUT"; // 재고 0, 입고 예정 없음
    public static final String STATUS_WAITING = "WAITING";   // 재고가 최소 발송 기준 미만 (발송 대기)
    public static final String STATUS_READY = "READY";       // 재고 충분, 발송 가능
    public static final String STATUS_DONE = "DONE";         // 대기 중인 신청 없음 (발송 완료)

    private final RestockSubscriptionRepository subscriptionRepository;
    private final RestockPlanRepository planRepository;
    private final RestockAlertService restockAlertService;
    private final ProductClient productClient;

    @Transactional(readOnly = true)
    public StatusResponse status() {
        AlertSetting setting = restockAlertService.getSettings();

        String productError = null;
        Map<String, OptionInfo> infos = Map.of();
        try {
            infos = optionInfos();
        } catch (RestClientException ex) {
            productError = "상품 서비스 호출 실패: 현재 재고를 표시할 수 없습니다.";
            log.warn("[STATUS] product service call failed", ex);
        }

        Map<String, LocalDate> plans = planRepository.findAll().stream()
                .filter(p -> p.getExpectedDate() != null)
                .collect(Collectors.toMap(RestockPlan::getOptionId, RestockPlan::getExpectedDate));

        Map<String, List<RestockSubscription>> byOption = new LinkedHashMap<>();
        subscriptionRepository.findAllByOrderByCreatedAtDesc().stream()
                .sorted(Comparator.comparing(RestockSubscription::getCreatedAt))
                .forEach(s -> byOption.computeIfAbsent(s.getOptionId(), k -> new ArrayList<>()).add(s));

        List<OptionRow> rows = new ArrayList<>();
        for (Map.Entry<String, List<RestockSubscription>> e : byOption.entrySet()) {
            rows.add(toRow(e.getKey(), e.getValue(), infos.get(e.getKey()), plans.get(e.getKey()), setting.getMinStock()));
        }
        rows.sort(Comparator.comparing(OptionRow::lastRequestedAt).reversed());
        return new StatusResponse(rows, setting, productError);
    }

    @Transactional
    public RestockPlan savePlan(String optionId, LocalDate expectedDate) {
        if (expectedDate == null) {
            planRepository.deleteById(optionId);
            return new RestockPlan(optionId, null);
        }
        return planRepository.save(new RestockPlan(optionId, expectedDate));
    }

    private OptionRow toRow(String optionId, List<RestockSubscription> subs, OptionInfo info,
                            LocalDate expectedDate, int minStock) {
        RestockSubscription first = subs.get(0);
        int waiting = (int) subs.stream().filter(s -> s.getStatus() == SubscriptionStatus.WAITING).count();
        Integer stock = info == null ? null : info.quantity();
        return new OptionRow(
                optionId,
                info != null ? info.productId() : first.getProductId(),
                info != null ? info.productName() : first.getProductName(),
                first.getSize(),
                first.getColor(),
                info == null ? null : info.imageVersion(),
                info == null ? List.of(first.getColor()) : info.colors(),
                stock,
                subs.size(),
                waiting,
                subs.get(0).getCreatedAt(),
                subs.get(subs.size() - 1).getCreatedAt(),
                expectedDate,
                status(waiting, stock, expectedDate, minStock)
        );
    }

    static String status(int waiting, Integer stock, LocalDate expectedDate, int minStock) {
        if (waiting == 0) {
            return STATUS_DONE;
        }
        if (stock == null) {
            return STATUS_WAITING;
        }
        if (stock <= 0 && expectedDate == null) {
            return STATUS_SOLD_OUT;
        }
        return stock >= minStock ? STATUS_READY : STATUS_WAITING;
    }

    private Map<String, OptionInfo> optionInfos() {
        Map<String, OptionInfo> map = new HashMap<>();
        List<ProductClient.ProductResponse> products = productClient.getProducts();
        if (products == null) {
            return map;
        }
        for (ProductClient.ProductResponse p : products) {
            List<String> colors = p.options().stream().map(ProductClient.ProductOption::color).distinct().toList();
            for (ProductClient.ProductOption o : p.options()) {
                map.put(o.optionId(), new OptionInfo(p.productId(), p.name(), p.imageVersion(), colors, o.quantity()));
            }
        }
        return map;
    }

    private record OptionInfo(String productId, String productName, Long imageVersion, List<String> colors, int quantity) {
    }

    public record OptionRow(String optionId, String productId, String productName, String size, String color,
                            Long imageVersion, List<String> colors, Integer currentStock,
                            int subscriberCount, int waitingCount,
                            LocalDateTime firstRequestedAt, LocalDateTime lastRequestedAt,
                            LocalDate expectedDate, String status) {
    }

    public record StatusResponse(List<OptionRow> rows, AlertSetting settings, String productError) {
    }
}
