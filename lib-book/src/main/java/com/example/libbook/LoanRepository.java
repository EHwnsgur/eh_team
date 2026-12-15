package com.example.libbook;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanRepository extends JpaRepository<Loan, String> {

    List<Loan> findAllByOrderByCreatedAtDesc();

    List<Loan> findAllByStatus(LoanStatus status);

    long countByIsbnAndStatus(String isbn, LoanStatus status);
}
