package com.bookworm.backend.dto.response;

import com.bookworm.backend.entity.PaymentOrder;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class PaymentVerificationResponse {
    private Long paymentOrderId;
    private String razorpayPaymentId;
    private PaymentOrder.Status status;
    private List<Long> purchaseTransactionIds;
    private List<Long> rentTransactionIds;
    private Integer loyaltyPointsEarned;
}
