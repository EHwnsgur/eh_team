package com.example.mallrestockalert;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RestockAlertController {

    private final RestockAlertService restockAlertService;
    private final ProductClient productClient;

    /** 재입고 알림 신청 (품절 옵션만 가능, 알림은 이메일로만 발송) */
    @PostMapping("/alerts")
    public RestockSubscription subscribe(@RequestBody SubscribeRequest request) {
        if (isBlank(request.optionId()) || isBlank(request.customerName()) || isBlank(request.contact())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "optionId, customerName, contact are required");
        }
        ProductClient.OptionResponse option;
        try {
            option = productClient.getOption(request.optionId());
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "option not found: " + request.optionId(), ex);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product service call failed", ex);
        }

        try {
            return restockAlertService.subscribe(option, request.customerName().trim(), request.contact().trim());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
    }

    @GetMapping("/alerts")
    public List<RestockSubscription> subscriptions() {
        return restockAlertService.findAllSubscriptions();
    }

    @GetMapping("/notifications")
    public List<RestockNotification> notifications() {
        return restockAlertService.findAllNotifications();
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

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public record SubscribeRequest(String optionId, String customerName, String contact) {
    }
}
