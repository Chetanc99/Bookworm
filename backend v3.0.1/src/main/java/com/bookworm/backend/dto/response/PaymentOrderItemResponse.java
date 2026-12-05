package com.bookworm.backend.dto.response;

import com.bookworm.backend.entity.PaymentOrderItem;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class PaymentOrderItemResponse {
    private Long productId;
    private String productTitle;
    private PaymentOrderItem.Kind kind;
    private Integer rentDays;
    private BigDecimal amount;

    public static PaymentOrderItemResponse from(PaymentOrderItem item) {
        return PaymentOrderItemResponse.builder()
                .productId(item.getProduct().getProductId())
                .productTitle(item.getProduct().getTitle())
                .kind(item.getKind())
                .rentDays(item.getRentDays())
                .amount(item.getUnitAmount())
                .build();
    }
}
