package com.example.mallrestockalert;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class ProductClientConfig {

    @Bean
    public RestClient productRestClient(@Value("${mall.product.url}") String productUrl) {
        return RestClient.builder()
                .baseUrl(productUrl)
                .build();
    }
}
