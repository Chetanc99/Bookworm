package com.bookworm.backend.repository;

import com.bookworm.backend.entity.PaymentOrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentOrderItemRepository extends JpaRepository<PaymentOrderItem, Long> {
    List<PaymentOrderItem> findByPaymentOrder_PaymentOrderId(Long paymentOrderId);
}
