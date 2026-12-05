package com.bookworm.backend.repository;

import com.bookworm.backend.entity.RentTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

public interface RentTransactionRepository extends JpaRepository<RentTransaction, Long> {
    Page<RentTransaction> findByUserId(Long userId, Pageable pageable);

    List<RentTransaction> findByStatusAndEndDateBefore(RentTransaction.Status status, LocalDateTime now);

    List<RentTransaction> findByPaymentOrderId(Long paymentOrderId);
}
