package com.example.mallproduct;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class OrderClientConfig {

    @Bean
    public RestClient orderRestClient(@Value("${mall.order.url}") String orderUrl) {
        return RestClient.builder()
                .baseUrl(orderUrl)
                .build();
    }
}
