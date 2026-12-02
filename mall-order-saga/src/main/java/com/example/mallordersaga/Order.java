package com.example.mallordersaga;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "orders_tbl")
public class Order {
    @Id
    private String orderId;
    private String productId;
    private String optionId;
    private String productName;
    private String size;
    private String color;
    private Integer quantity;
    private Integer amount;
    @Enumerated(EnumType.STRING)
    private OrderStatus status;
    private String reason;
    private LocalDateTime createdAt;
}
