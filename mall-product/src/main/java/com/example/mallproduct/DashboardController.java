package com.example.mallproduct;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 관리자 대시보드. 상품 현황은 상품 서비스 DB에서, 거래 현황은 주문 서비스 통계 API에서 가져와 합친다.
 * 주문 서비스가 꺼져 있어도 상품 현황은 보여 주고, orderError에 사유를 담는다.
 */
@Slf4j
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private static final List<String> CATEGORY_ORDER = List.of("TOP", "BOTTOM", "OUTER", "ETC");

    private final InventoryService inventoryService;
    private final OrderClient orderClient;

    @GetMapping
    public Dashboard dashboard() {
        List<Product> products = inventoryService.findAllProducts();
        Map<String, String> categoryOf = new LinkedHashMap<>();
        int totalOptions = 0, soldOutOptions = 0, soldOutProducts = 0, partialSoldOutProducts = 0, totalStock = 0;
        for (Product p : products) {
            categoryOf.put(p.getProductId(), p.getCategory() == null ? "ETC" : p.getCategory());
            List<InventoryItem> options = inventoryService.optionsOf(p.getProductId());
            long out = options.stream().filter(o -> o.getQuantity() <= 0).count();
            totalOptions += options.size();
            soldOutOptions += (int) out;
            totalStock += options.stream().mapToInt(o -> Math.max(o.getQuantity(), 0)).sum();
            if (!options.isEmpty() && out == options.size()) {
                soldOutProducts++;
            } else if (out > 0) {
                partialSoldOutProducts++;
            }
        }
        ProductSummary productSummary = new ProductSummary(products.size(), totalOptions, soldOutOptions,
                soldOutProducts, partialSoldOutProducts, totalStock);

        OrderClient.OrderStats orders = null;
        String orderError = null;
        try {
            orders = orderClient.getStats();
        } catch (RestClientException ex) {
            log.warn("[DASHBOARD] order stats unavailable: {}", ex.getMessage());
            orderError = "주문 서비스에 연결할 수 없어 거래 통계를 표시하지 못했습니다.";
        }

        return new Dashboard(productSummary, orders, categoryStats(orders, categoryOf), orderError);
    }

    /** 주문 서비스의 상품별 통계에 상품 서비스의 카테고리를 붙여 카테고리별로 합친다 */
    private List<CategoryStat> categoryStats(OrderClient.OrderStats orders, Map<String, String> categoryOf) {
        Map<String, CategoryStat> byCategory = new LinkedHashMap<>();
        for (String c : CATEGORY_ORDER) {
            byCategory.put(c, new CategoryStat(c, 0, 0, 0));
        }
        if (orders != null && orders.byProduct() != null) {
            for (OrderClient.ProductStat s : orders.byProduct()) {
                String category = categoryOf.getOrDefault(s.productId(), "ETC");
                byCategory.merge(category, new CategoryStat(category, s.orders(), s.quantity(), s.amount()),
                        (a, b) -> new CategoryStat(a.category(), a.orders() + b.orders(),
                                a.quantity() + b.quantity(), a.amount() + b.amount()));
            }
        }
        return new ArrayList<>(byCategory.values());
    }

    public record ProductSummary(int totalProducts, int totalOptions, int soldOutOptions,
                                 int soldOutProducts, int partialSoldOutProducts, int totalStock) {
    }

    public record CategoryStat(String category, int orders, int quantity, long amount) {
    }

    public record Dashboard(ProductSummary products, OrderClient.OrderStats orders,
                            List<CategoryStat> categories, String orderError) {
    }
}
