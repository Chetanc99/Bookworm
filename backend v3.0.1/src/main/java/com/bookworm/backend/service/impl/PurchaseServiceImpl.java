package com.bookworm.backend.service.impl;

import com.bookworm.backend.dto.response.PurchaseTransactionResponse;
import com.bookworm.backend.entity.LoyaltyLedger;
import com.bookworm.backend.entity.PurchaseItem;
import com.bookworm.backend.entity.PurchaseTransaction;
import com.bookworm.backend.exception.ResourceNotFoundException;
import com.bookworm.backend.mapper.PurchaseMapper;
import com.bookworm.backend.repository.LoyaltyLedgerRepository;
import com.bookworm.backend.repository.PurchaseItemRepository;
import com.bookworm.backend.repository.PurchaseTransactionRepository;
import com.bookworm.backend.service.PurchaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PurchaseServiceImpl implements PurchaseService {

    private final PurchaseTransactionRepository purchaseTransactionRepository;
    private final PurchaseItemRepository purchaseItemRepository;
    private final LoyaltyLedgerRepository loyaltyLedgerRepository;
    private final PurchaseMapper mapper;

    @Override
    public Page<PurchaseTransactionResponse> getHistory(Long userId, Pageable pageable) {
        return purchaseTransactionRepository.findByUserId(userId, pageable)
                .map(tx -> mapper.toResponse(tx, itemsFor(tx.getPurchaseTransactionId()),
                        pointsEarnedFor(tx.getPurchaseTransactionId())));
    }

    @Override
    public PurchaseTransactionResponse getById(Long userId, Long purchaseTransactionId) {
        PurchaseTransaction transaction = purchaseTransactionRepository.findById(purchaseTransactionId)
                .filter(tx -> tx.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "PurchaseTransaction", "purchase_transaction_id", purchaseTransactionId));
        return mapper.toResponse(transaction, itemsFor(purchaseTransactionId),
                pointsEarnedFor(purchaseTransactionId));
    }

    private List<PurchaseItem> itemsFor(Long purchaseTransactionId) {
        return purchaseItemRepository.findByPurchaseTransaction_PurchaseTransactionId(purchaseTransactionId);
    }

    private int pointsEarnedFor(Long purchaseTransactionId) {
        return loyaltyLedgerRepository
                .findByReferenceTypeAndReferenceId("PURCHASE_TRANSACTION", purchaseTransactionId)
                .map(LoyaltyLedger::getPoints)
                .orElse(0);
    }
}
