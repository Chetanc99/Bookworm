package com.bookworm.backend.service.impl;

import com.bookworm.backend.dto.response.RentTransactionResponse;
import com.bookworm.backend.entity.RentTransaction;
import com.bookworm.backend.exception.ResourceNotFoundException;
import com.bookworm.backend.mapper.RentMapper;
import com.bookworm.backend.repository.RentTransactionRepository;
import com.bookworm.backend.service.RentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RentServiceImpl implements RentService {

    private final RentTransactionRepository rentTransactionRepository;
    private final RentMapper mapper;

    @Override
    public Page<RentTransactionResponse> getHistory(Long userId, Pageable pageable) {
        return rentTransactionRepository.findByUserId(userId, pageable).map(mapper::toResponse);
    }

    @Override
    public RentTransactionResponse getById(Long userId, Long rentTransactionId) {
        RentTransaction transaction = rentTransactionRepository.findById(rentTransactionId)
                .filter(tx -> tx.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "RentTransaction", "rent_transaction_id", rentTransactionId));
        return mapper.toResponse(transaction);
    }
}
