package com.bookworm.backend.repository;

import com.bookworm.backend.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByRazorpayPaymentId(String razorpayPaymentId);

    List<PaymentTransaction> findByPaymentOrder_PaymentOrderIdAndStatus(Long paymentOrderId, PaymentTransaction.Status status);

    boolean existsByPaymentOrder_PaymentOrderIdAndStatus(Long paymentOrderId, PaymentTransaction.Status status);
}
