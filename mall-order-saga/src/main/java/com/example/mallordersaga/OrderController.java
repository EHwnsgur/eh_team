package com.example.mallordersaga;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderSagaService orderSagaService;
    private final OrderStatsService orderStatsService;
    private final ProductClient productClient;

    /** 관리자 대시보드용 주문 통계 (상품 서비스가 호출) */
    @GetMapping("/stats")
    public OrderStatsService.OrderStats stats() {
        return orderStatsService.stats();
    }

    @PostMapping
    public Order create(@RequestBody CreateOrderRequest request) {
        if (request.getOptionId() == null || request.getQuantity() == null || request.getQuantity() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "optionId, quantity(>=1) are required");
        }
        ProductClient.OptionResponse option = getOption(request.getOptionId());
        return orderSagaService.createOrder(option, request.getQuantity());
    }

    /** 고객 주문 취소 → OrderCancelled 발행, 상품 서비스가 재고 복구 */
    @PostMapping("/{orderId}/cancel")
    public Order cancel(@PathVariable String orderId) {
        try {
            return orderSagaService.cancelByCustomer(orderId);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
    }

    @GetMapping
    public List<Order> list() {
        return orderSagaService.findAll();
    }

    @GetMapping("/events")
    public List<SagaEventLog> events() {
        return orderSagaService.findAllEvents();
    }

    /** 화면용: 상품 서비스의 상품/옵션 목록 */
    @GetMapping("/products")
    public List<ProductClient.ProductResponse> products() {
        try {
            return productClient.getProducts();
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product service call failed", ex);
        }
    }

    @GetMapping("/inventory/{optionId}")
    public ProductClient.OptionResponse getInventory(@PathVariable String optionId) {
        return getOption(optionId);
    }

    private ProductClient.OptionResponse getOption(String optionId) {
        try {
            return productClient.getOption(optionId);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "option not found: " + optionId, ex);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product service call failed", ex);
        }
    }
}
