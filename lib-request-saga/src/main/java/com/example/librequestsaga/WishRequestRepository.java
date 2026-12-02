package com.example.librequestsaga;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface WishRequestRepository extends JpaRepository<WishRequest, String> {

    List<WishRequest> findAllByOrderByCreatedAtDesc();

    /** 같은 ISBN으로 진행 중인 신청이 있는지 */
    boolean existsByIsbnAndStatusIn(String isbn, Collection<RequestStatus> statuses);
}
