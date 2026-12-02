package com.example.libpurchasesaga;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PurchaseRepository extends JpaRepository<Purchase, String> {

    List<Purchase> findAllByOrderByCreatedAtDesc();

    @Query("select coalesce(sum(p.price), 0) from Purchase p where p.status = com.example.libpurchasesaga.PurchaseStatus.PURCHASED")
    long sumPurchased();
}
