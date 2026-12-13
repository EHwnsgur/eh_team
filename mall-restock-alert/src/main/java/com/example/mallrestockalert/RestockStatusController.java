package com.example.mallrestockalert;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Map;

/** 상품별 재입고 알림 현황 + 알림 발송 설정 (발송 채널: 이메일) */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RestockStatusController {

    private final RestockStatusService restockStatusService;
    private final RestockAlertService restockAlertService;
    private final ProductClient productClient;

    @GetMapping("/status")
    public RestockStatusService.StatusResponse status() {
        return restockStatusService.status();
    }

    /** 재입고 예정일 저장 (expectedDate 비우면 삭제) */
    @PutMapping("/options/{optionId}/plan")
    public RestockPlan savePlan(@PathVariable String optionId, @RequestBody PlanRequest request) {
        return restockStatusService.savePlan(optionId, request.expectedDate());
    }

    /** 수동 발송: 현재 재고를 상품 서비스에서 조회한 뒤 발송 대상 설정대로 이메일 발송 */
    @PostMapping("/options/{optionId}/send")
    public Map<String, Object> send(@PathVariable String optionId) {
        ProductClient.OptionResponse option;
        try {
            option = productClient.getOption(optionId);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "option not found: " + optionId, ex);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Product service call failed", ex);
        }
        try {
            int sent = restockAlertService.sendManually(optionId, option.quantity());
            return Map.of("optionId", optionId, "sent", sent, "stock", option.quantity());
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
        }
    }

    @GetMapping("/settings")
    public AlertSetting settings() {
        return restockAlertService.getSettings();
    }

    @PutMapping("/settings")
    public AlertSetting saveSettings(@RequestBody SettingRequest request) {
        try {
            return restockAlertService.saveSettings(request.sendMode(), request.minStock(), request.targetMode());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    public record PlanRequest(LocalDate expectedDate) {
    }

    public record SettingRequest(String sendMode, Integer minStock, String targetMode) {
    }
}
