package com.example.libpurchasesaga;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PurchaseController {

    private final PurchaseService purchaseService;
    private final SagaEventLogRepository sagaEventLogRepository;

    @GetMapping("/purchases")
    public List<Purchase> purchases() {
        return purchaseService.findAll();
    }

    @GetMapping("/budget")
    public PurchaseService.Budget budget() {
        return purchaseService.budget();
    }

    @GetMapping("/events")
    public List<SagaEventLog> events() {
        return sagaEventLogRepository.findTop200ByOrderByCreatedAtDesc();
    }
}
