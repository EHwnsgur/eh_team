package com.example.mallordersaga;

import lombok.Data;

@Data
public class CreateOrderRequest {
    private String optionId;
    private Integer quantity;
}
