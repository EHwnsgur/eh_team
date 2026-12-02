package com.example.librequestsaga;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class BookClientConfig {

    @Bean
    public RestClient bookRestClient(@Value("${lib.book.url}") String bookUrl) {
        return RestClient.builder()
                .baseUrl(bookUrl)
                .build();
    }
}
