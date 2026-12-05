package com.bookworm.backend.service;

import com.bookworm.backend.dto.response.RentTransactionResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface RentService {

    Page<RentTransactionResponse> getHistory(Long userId, Pageable pageable);

    RentTransactionResponse getById(Long userId, Long rentTransactionId);
}
