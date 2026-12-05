package com.bookworm.backend.dto.response;

import com.bookworm.backend.entity.PaymentOrder;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class PaymentOrderResponse {
    private Long paymentOrderId;
    private String razorpayOrderId;
    private String keyId;
    private Long amountPaise;
    private BigDecimal amount;
    private String currency;
    private PaymentOrder.Status status;
    private Integer attemptCount;
    private LocalDateTime expiresAt;
    private List<PaymentOrderItemResponse> items;

    public static PaymentOrderResponse from(PaymentOrder order, String keyId, List<PaymentOrderItemResponse> items) {
        return PaymentOrderResponse.builder()
                .paymentOrderId(order.getPaymentOrderId())
                .razorpayOrderId(order.getRazorpayOrderId())
                .keyId(keyId)
                .amountPaise(order.getAmountPaise())
                .amount(BigDecimal.valueOf(order.getAmountPaise()).movePointLeft(2))
                .currency(order.getCurrency())
                .status(order.getStatus())
                .attemptCount(order.getAttemptCount())
                .expiresAt(order.getExpiresAt())
                .items(items)
                .build();
    }
}
