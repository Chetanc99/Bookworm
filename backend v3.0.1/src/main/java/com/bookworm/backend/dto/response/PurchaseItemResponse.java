package com.bookworm.backend.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
@AllArgsConstructor
public class PurchaseItemResponse {
    private Long purchaseItemId;
    private Long productId;
    private String productTitle;
    private BigDecimal unitPrice;
    // Product base language and, when it is not English, the English
    // translation title. InvoicePdfRenderer uses these to choose the title
    // printed on receipts; existing clients can still read productTitle.
    private String productLanguageName;
    private String englishTitle;
}
