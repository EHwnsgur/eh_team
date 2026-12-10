package com.example.mallordersaga;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** 통계의 "이번 달 / 이번 주"를 한국 시간 기준으로 계산 (테스트에서는 고정 시각으로 바꿀 수 있음) */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
