package com.bookworm.backend.service.impl;

import com.bookworm.backend.dto.response.PurchaseTransactionResponse;
import com.bookworm.backend.entity.CartItem;
import com.bookworm.backend.entity.LoyaltyLedger;
import com.bookworm.backend.entity.PaymentOrder;
import com.bookworm.backend.entity.PaymentOrderItem;
import com.bookworm.backend.entity.Product;
import com.bookworm.backend.entity.PurchaseItem;
import com.bookworm.backend.entity.PurchaseTransaction;
import com.bookworm.backend.entity.RentTransaction;
import com.bookworm.backend.entity.RoyaltyLedger;
import com.bookworm.backend.entity.User;
import com.bookworm.backend.entity.UserShelf;
import com.bookworm.backend.exception.PaymentException;
import com.bookworm.backend.mapper.PurchaseMapper;
import com.bookworm.backend.repository.CartItemRepository;
import com.bookworm.backend.repository.CartRepository;
import com.bookworm.backend.repository.LoyaltyLedgerRepository;
import com.bookworm.backend.repository.PurchaseItemRepository;
import com.bookworm.backend.repository.PurchaseTransactionRepository;
import com.bookworm.backend.repository.RentTransactionRepository;
import com.bookworm.backend.repository.UserRepository;
import com.bookworm.backend.repository.UserShelfRepository;
import com.bookworm.backend.service.MailService;
import com.bookworm.backend.service.PaymentFulfillmentService;
import com.bookworm.backend.service.RoyaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentFulfillmentServiceImpl implements PaymentFulfillmentService {

    private static final BigDecimal POINTS_PER_CURRENCY_UNIT = BigDecimal.ONE;

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final PurchaseTransactionRepository purchaseTransactionRepository;
    private final PurchaseItemRepository purchaseItemRepository;
    private final RentTransactionRepository rentTransactionRepository;
    private final UserShelfRepository userShelfRepository;
    private final LoyaltyLedgerRepository loyaltyLedgerRepository;
    private final UserRepository userRepository;
    private final RoyaltyService royaltyService;
    private final MailService mailService;
    private final InvoicePdfRenderer invoicePdfRenderer;
    private final PurchaseMapper purchaseMapper;

    @Override
    @Transactional
    public FulfillmentResult fulfill(PaymentOrder order) {
        List<PaymentOrderItem> lines = order.getItems();
        List<PaymentOrderItem> purchases = lines.stream()
                .filter(line -> line.getKind() == PaymentOrderItem.Kind.PURCHASE)
                .toList();
        List<PaymentOrderItem> rentals = lines.stream()
                .filter(line -> line.getKind() == PaymentOrderItem.Kind.RENT)
                .toList();

        List<Long> purchaseIds = new ArrayList<>();
        List<Long> rentIds = new ArrayList<>();
        int pointsEarned = 0;

        if (!purchases.isEmpty()) {
            pointsEarned = fulfillPurchases(order, purchases, purchaseIds);
        }
        for (PaymentOrderItem line : rentals) {
            rentIds.add(fulfillRental(order, line));
        }

        removePaidCartItems(order.getUserId(), lines);

        return new FulfillmentResult(purchaseIds, rentIds, pointsEarned);
    }

    private int fulfillPurchases(PaymentOrder order, List<PaymentOrderItem> lines, List<Long> purchaseIds) {
        BigDecimal total = lines.stream().map(PaymentOrderItem::getUnitAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        PurchaseTransaction transaction = purchaseTransactionRepository.save(PurchaseTransaction.builder()
                .userId(order.getUserId())
                .totalAmount(total)
                .status(PurchaseTransaction.Status.COMPLETED)
                .paymentOrderId(order.getPaymentOrderId())
                .razorpayOrderId(order.getRazorpayOrderId())
                .razorpayPaymentId(currentPaymentId(order))
                .build());
        purchaseIds.add(transaction.getPurchaseTransactionId());

        List<PurchaseItem> savedItems = new ArrayList<>();
        for (PaymentOrderItem line : lines) {
            Product product = line.getProduct();
            savedItems.add(purchaseItemRepository.save(PurchaseItem.builder()
                    .purchaseTransaction(transaction)
                    .product(product)
                    .unitPrice(line.getUnitAmount())
                    .build()));

            royaltyService.recordForProduct(product, line.getUnitAmount(),
                    RoyaltyLedger.SourceType.PURCHASE, transaction.getPurchaseTransactionId());

            grantShelfAccess(order.getUserId(), product, UserShelf.Source.PURCHASE,
                    transaction.getPurchaseTransactionId(), null);
        }

        int pointsEarned = total.multiply(POINTS_PER_CURRENCY_UNIT)
                .setScale(0, RoundingMode.DOWN).intValueExact();
        if (pointsEarned > 0) {
            loyaltyLedgerRepository.save(LoyaltyLedger.builder()
                    .userId(order.getUserId())
                    .entryType(LoyaltyLedger.EntryType.EARN)
                    .points(pointsEarned)
                    .reason("Purchase")
                    .referenceType("PURCHASE_TRANSACTION")
                    .referenceId(transaction.getPurchaseTransactionId())
                    .build());
        }

        PurchaseTransactionResponse response =
                purchaseMapper.toResponse(transaction, savedItems, pointsEarned);
        sendReceiptEmail(order, lines, response);
        return pointsEarned;
    }

    private Long fulfillRental(PaymentOrder order, PaymentOrderItem line) {
        if (line.getRentDays() == null || line.getRentDays() <= 0) {
            throw new PaymentException("Paid rental line has invalid rentDays");
        }
        Product product = line.getProduct();
        LocalDateTime startDate = LocalDateTime.now();
        LocalDateTime endDate = startDate.plusDays(line.getRentDays());
        BigDecimal rentRate = line.getUnitAmount()
                .divide(BigDecimal.valueOf(line.getRentDays()), 2, RoundingMode.HALF_UP);

        RentTransaction transaction = rentTransactionRepository.save(RentTransaction.builder()
                .userId(order.getUserId())
                .product(product)
                .rentDays(line.getRentDays())
                .rentRate(rentRate)
                .totalAmount(line.getUnitAmount())
                .startDate(startDate)
                .endDate(endDate)
                .status(RentTransaction.Status.ACTIVE)
                .paymentOrderId(order.getPaymentOrderId())
                .razorpayOrderId(order.getRazorpayOrderId())
                .razorpayPaymentId(currentPaymentId(order))
                .build());

        royaltyService.recordForProduct(product, line.getUnitAmount(),
                RoyaltyLedger.SourceType.RENT, transaction.getRentTransactionId());
        grantShelfAccess(order.getUserId(), product, UserShelf.Source.RENT,
                transaction.getRentTransactionId(), endDate);
        return transaction.getRentTransactionId();
    }

    private void grantShelfAccess(Long userId, Product product, UserShelf.Source source,
                                  Long referenceId, LocalDateTime expiresAt) {
        if (userShelfRepository.existsByUserIdAndProduct_ProductIdAndSource(
                userId, product.getProductId(), source)) {
            return;
        }
        userShelfRepository.save(UserShelf.builder()
                .userId(userId)
                .product(product)
                .source(source)
                .sourceReferenceId(referenceId)
                .expiresAt(expiresAt)
                .build());
    }

    private void removePaidCartItems(Long userId, List<PaymentOrderItem> lines) {
        cartRepository.findByUserId(userId).ifPresent(cart -> {
            for (PaymentOrderItem line : lines) {
                CartItem.Intent intent = line.getKind() == PaymentOrderItem.Kind.RENT
                        ? CartItem.Intent.RENT : CartItem.Intent.PURCHASE;
                cartItemRepository.findByCart_CartIdAndProduct_ProductIdAndIntent(
                                cart.getCartId(), line.getProduct().getProductId(), intent)
                        .filter(item -> intent != CartItem.Intent.RENT
                                || java.util.Objects.equals(item.getRentDays(), line.getRentDays()))
                        .ifPresent(cartItemRepository::delete);
            }
        });
    }

    private String currentPaymentId(PaymentOrder order) {
        return order.getPaidByPaymentId();
    }

    private void sendReceiptEmail(PaymentOrder order, List<PaymentOrderItem> lines,
                                  PurchaseTransactionResponse response) {
        try {
            userRepository.findById(order.getUserId()).ifPresent(user -> {
                StringBuilder body = new StringBuilder()
                        .append("Thanks for your purchase, ").append(user.getFullName()).append("!\n\n")
                        .append("Order #").append(response.getPurchaseTransactionId()).append("\n");
                for (PaymentOrderItem line : lines) {
                    body.append(" - ").append(line.getProduct().getTitle())
                            .append(" (₹").append(line.getUnitAmount()).append(")\n");
                }
                body.append("\nTotal: ₹").append(response.getTotalAmount());
                if (response.getLoyaltyPointsEarned() != null && response.getLoyaltyPointsEarned() > 0) {
                    body.append("\nLoyalty points earned: ").append(response.getLoyaltyPointsEarned());
                }
                body.append("\n\nYour purchases are available on your Bookworm shelf.");

                byte[] invoice = invoicePdfRenderer.render(
                        response, user.getFullName(), user.getEmail());
                mailService.sendWithAttachment(user.getEmail(),
                        "Your Bookworm order #" + response.getPurchaseTransactionId(),
                        body.toString(),
                        "bookworm-invoice-" + response.getPurchaseTransactionId() + ".pdf",
                        invoice, "application/pdf");
            });
        } catch (Exception ex) {
            log.warn("Failed to send receipt email for payment order {}: {}",
                    order.getPaymentOrderId(), ex.getMessage());
        }
    }
}
