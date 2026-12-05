package com.bookworm.backend.service;

import com.bookworm.backend.entity.PaymentOrder;

import java.util.List;

public interface PaymentFulfillmentService {

    FulfillmentResult fulfill(PaymentOrder order);

    record FulfillmentResult(
            List<Long> purchaseTransactionIds,
            List<Long> rentTransactionIds,
            int loyaltyPointsEarned) {
    }
}
