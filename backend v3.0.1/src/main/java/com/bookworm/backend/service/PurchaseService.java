package com.bookworm.backend.service;

import com.bookworm.backend.dto.response.PurchaseTransactionResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface PurchaseService {

    Page<PurchaseTransactionResponse> getHistory(Long userId, Pageable pageable);

    PurchaseTransactionResponse getById(Long userId, Long purchaseTransactionId);
}
