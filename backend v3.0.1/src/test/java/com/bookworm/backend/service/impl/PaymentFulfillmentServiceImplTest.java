package com.bookworm.backend.service.impl;

import com.bookworm.backend.entity.*;
import com.bookworm.backend.repository.*;
import com.bookworm.backend.service.MailService;
import com.bookworm.backend.service.RoyaltyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentFulfillmentServiceImplTest {

    @Mock private CartRepository cartRepository;
    @Mock private CartItemRepository cartItemRepository;
    @Mock private PurchaseTransactionRepository purchaseTransactionRepository;
    @Mock private PurchaseItemRepository purchaseItemRepository;
    @Mock private RentTransactionRepository rentTransactionRepository;
    @Mock private UserShelfRepository userShelfRepository;
    @Mock private LoyaltyLedgerRepository loyaltyLedgerRepository;
    @Mock private UserRepository userRepository;
    @Mock private RoyaltyService royaltyService;
    @Mock private MailService mailService;
    @Mock private InvoicePdfRenderer invoicePdfRenderer;
    @Mock private com.bookworm.backend.mapper.PurchaseMapper purchaseMapper;

    @InjectMocks private PaymentFulfillmentServiceImpl service;

    @Test
    void grantsAccessRecordsRoyaltiesAndClearsPaidCartItems() {
        Product book = Product.builder().productId(5L).title("Dune").build();
        Product rental = Product.builder().productId(6L).title("Dune 2").build();

        PaymentOrder order = PaymentOrder.builder()
                .paymentOrderId(10L)
                .userId(2L)
                .razorpayOrderId("order_1")
                .paidByPaymentId("pay_1")
                .build();
        order.setItems(List.of(
                PaymentOrderItem.builder().paymentOrder(order).product(book)
                        .kind(PaymentOrderItem.Kind.PURCHASE).unitAmount(new BigDecimal("100.00")).build(),
                PaymentOrderItem.builder().paymentOrder(order).product(rental)
                        .kind(PaymentOrderItem.Kind.RENT).rentDays(3)
                        .unitAmount(new BigDecimal("90.00")).build()));

        Cart cart = Cart.builder().cartId(7L).userId(2L).build();
        CartItem purchaseItem = CartItem.builder().cartItemId(1L).cart(cart).product(book)
                .intent(CartItem.Intent.PURCHASE).build();
        CartItem rentItem = CartItem.builder().cartItemId(2L).cart(cart).product(rental)
                .intent(CartItem.Intent.RENT).rentDays(3).build();

        PurchaseTransaction savedPurchase = PurchaseTransaction.builder()
                .purchaseTransactionId(77L).userId(2L).build();
        RentTransaction savedRent = RentTransaction.builder()
                .rentTransactionId(88L).userId(2L).product(rental).build();

        when(purchaseTransactionRepository.save(any())).thenReturn(savedPurchase);
        when(purchaseItemRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rentTransactionRepository.save(any())).thenReturn(savedRent);
        when(cartRepository.findByUserId(2L)).thenReturn(Optional.of(cart));
        when(cartItemRepository.findByCart_CartIdAndProduct_ProductIdAndIntent(7L, 5L, CartItem.Intent.PURCHASE))
                .thenReturn(Optional.of(purchaseItem));
        when(cartItemRepository.findByCart_CartIdAndProduct_ProductIdAndIntent(7L, 6L, CartItem.Intent.RENT))
                .thenReturn(Optional.of(rentItem));

        var result = service.fulfill(order);

        assertThat(result.purchaseTransactionIds()).containsExactly(77L);
        assertThat(result.rentTransactionIds()).containsExactly(88L);
        assertThat(result.loyaltyPointsEarned()).isEqualTo(100);

        verify(royaltyService).recordForProduct(book, new BigDecimal("100.00"),
                RoyaltyLedger.SourceType.PURCHASE, 77L);
        verify(royaltyService).recordForProduct(rental, new BigDecimal("90.00"),
                RoyaltyLedger.SourceType.RENT, 88L);
        verify(userShelfRepository, times(2)).save(any());
        verify(cartItemRepository).delete(purchaseItem);
        verify(cartItemRepository).delete(rentItem);
    }
}
