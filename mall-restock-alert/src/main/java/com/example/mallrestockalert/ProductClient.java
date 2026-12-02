package com.example.mallrestockalert;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * 상품 서비스(mall-product) 동기 호출. 화면 표시와 주문 금액 계산용 조회만 한다.
 * 재고 차감은 Kafka 이벤트(OrderCreated)로만 처리한다.
 */
@Component
public class ProductClient {

    private final RestClient productRestClient;

    public ProductClient(RestClient productRestClient) {
        this.productRestClient = productRestClient;
    }

    public OptionResponse getOption(String optionId) {
        return productRestClient.get()
                .uri("/api/inventory/{optionId}", optionId)
                .retrieve()
                .body(OptionResponse.class);
    }

    public List<ProductResponse> getProducts() {
        return productRestClient.get()
                .uri("/api/products")
                .retrieve()
                .body(new ParameterizedTypeReference<List<ProductResponse>>() {});
    }

    public record OptionResponse(String optionId, String productId, String productName,
                                 String size, String color, int price, int quantity) {
    }

    public record ProductOption(String optionId, String size, String color, int quantity) {
    }

    public record ProductResponse(String productId, String name, String category, int price, Long imageVersion,
                                  String description, List<ProductOption> options) {
    }
}
