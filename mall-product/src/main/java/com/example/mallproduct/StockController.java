package com.example.mallproduct;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StockController {

    private final InventoryService inventoryService;
    private final SagaEventLogRepository sagaEventLogRepository;

    @GetMapping("/stocks")
    public Map<String, Integer> current() {
        return inventoryService.currentStock();
    }

    @GetMapping("/inventory")
    public List<InventoryItem> inventory() {
        return inventoryService.currentStockItems();
    }

    /** 옵션 단건 조회 (주문 서비스, 재입고 알림 서비스가 호출) */
    @GetMapping("/inventory/{optionId}")
    public OptionDetailResponse getOption(@PathVariable String optionId) {
        InventoryItem item = inventoryService.getInventoryItem(optionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "option not found: " + optionId));
        Product product = inventoryService.findProduct(item.getProductId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "product not found: " + item.getProductId()));
        return new OptionDetailResponse(item.getOptionId(), item.getProductId(), product.getName(),
                item.getSize(), item.getColor(), product.getPrice(), item.getQuantity());
    }

    /** 수량 직접 수정 */
    @PostMapping("/inventory/{optionId}")
    public InventoryItem upsert(@PathVariable String optionId, @RequestBody InventoryUpdateRequest request) {
        if (request.quantity() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be >= 0");
        }
        try {
            return inventoryService.upsert(optionId, request.quantity());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage());
        }
    }

    /** 입고 처리: 기존 수량에 더함. 품절 옵션이 입고되면 재입고 알림이 자동 발송된다. */
    @PostMapping("/inventory/{optionId}/restock")
    public InventoryItem restock(@PathVariable String optionId, @RequestBody InventoryUpdateRequest request) {
        if (request.quantity() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity must be > 0");
        }
        try {
            return inventoryService.restock(optionId, request.quantity());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage());
        }
    }

    @GetMapping("/events")
    public List<SagaEventLog> events() {
        return sagaEventLogRepository.findTop200ByOrderByCreatedAtDesc();
    }

    public record OptionDetailResponse(String optionId, String productId, String productName,
                                       String size, String color, int price, int quantity) {
    }

    public record InventoryUpdateRequest(int quantity) {
    }
}
