package com.example.mallordersaga;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, String> {
    List<Order> findAllByOrderByCreatedAtDesc();

    List<Order> findAllByCreatedAtGreaterThanEqual(LocalDateTime from);
}
