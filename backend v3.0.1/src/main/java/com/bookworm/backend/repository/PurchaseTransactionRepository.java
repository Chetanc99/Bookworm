package com.bookworm.backend.repository;

import com.bookworm.backend.entity.PurchaseTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface PurchaseTransactionRepository extends JpaRepository<PurchaseTransaction, Long> {
    Page<PurchaseTransaction> findByUserId(Long userId, Pageable pageable);

    List<PurchaseTransaction> findByPaymentOrderId(Long paymentOrderId);
}
