package com.example.libbook;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LoanService {

    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;

    /** 대출 신청(예약). 대출 가능 권수(소장 권수 - 예약 중 권수)가 있어야 한다. */
    @Transactional
    public Loan reserve(LoanRequest request) {
        if (request == null || isBlank(request.borrowerName()) || isBlank(request.contact())) {
            throw new IllegalArgumentException("이름과 연락처를 입력하세요.");
        }
        String isbn = BookService.normalizeIsbn(request.isbn());
        Book book = bookRepository.findById(isbn)
                .orElseThrow(() -> new NoSuchElementException("소장하지 않은 도서입니다: " + isbn));
        long reserved = loanRepository.countByIsbnAndStatus(isbn, LoanStatus.RESERVED);
        if (book.getCopies() - reserved <= 0) {
            throw new IllegalStateException("대출 가능한 권수가 없습니다.");
        }
        return loanRepository.save(new Loan(UUID.randomUUID().toString(), isbn, book.getTitle(),
                request.borrowerName().trim(), request.contact().trim(), LoanStatus.RESERVED,
                LocalDateTime.now(), null));
    }

    /** 대출 신청 취소. 예약 중인 신청만 취소할 수 있고, 취소하면 대출 가능 권수가 돌아온다. */
    @Transactional
    public Loan cancel(String loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new NoSuchElementException("대출 신청을 찾을 수 없습니다: " + loanId));
        if (loan.getStatus() != LoanStatus.RESERVED) {
            throw new IllegalStateException("이미 취소된 대출 신청입니다.");
        }
        loan.setStatus(LoanStatus.CANCELLED);
        loan.setCancelledAt(LocalDateTime.now());
        return loanRepository.save(loan);
    }

    @Transactional(readOnly = true)
    public List<Loan> list() {
        return loanRepository.findAllByOrderByCreatedAtDesc();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
