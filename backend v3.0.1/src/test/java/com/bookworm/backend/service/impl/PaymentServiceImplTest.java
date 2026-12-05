package com.bookworm.backend.service.impl;

import com.bookworm.backend.config.RazorpayProperties;
import com.bookworm.backend.dto.request.CreatePaymentOrderRequest;
import com.bookworm.backend.dto.request.VerifyPaymentRequest;
import com.bookworm.backend.entity.Cart;
import com.bookworm.backend.entity.CartItem;
import com.bookworm.backend.entity.PaymentOrder;
import com.bookworm.backend.entity.PaymentOrderItem;
import com.bookworm.backend.entity.PaymentTransaction;
import com.bookworm.backend.entity.Product;
import com.bookworm.backend.exception.PaymentVerificationException;
import com.bookworm.backend.repository.*;
import com.bookworm.backend.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock private RazorpayProperties properties;
    @Mock private RazorpayGateway gateway;
    @Mock private PaymentSignatureVerifier signatureVerifier;
    @Mock private CartRepository cartRepository;
    @Mock private CartItemRepository cartItemRepository;
    @Mock private PaymentOrderRepository paymentOrderRepository;
    @Mock private PaymentOrderItemRepository paymentOrderItemRepository;
    @Mock private PaymentTransactionRepository paymentTransactionRepository;
    @Mock private PaymentWebhookEventRepository webhookEventRepository;
    @Mock private PurchaseTransactionRepository purchaseTransactionRepository;
    @Mock private RentTransactionRepository rentTransactionRepository;
    @Mock private AcquisitionEligibilityService acquisitionEligibilityService;
    @Mock private PaymentFulfillmentService fulfillmentService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private PaymentServiceImpl service;

    private PaymentOrder order;

    @BeforeEach
    void setUp() {
        order = PaymentOrder.builder()
                .paymentOrderId(1L)
                .userId(2L)
                .razorpayOrderId("order_1")
                .idempotencyKey("checkout-key")
                .amountPaise(1000L)
                .currency("INR")
                .status(PaymentOrder.Status.ATTEMPTED)
                .attemptCount(1)
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .build();
    }

    @Test
    void createOrderReturnsExistingOrderForSameIdempotencyKey() {
        when(properties.isConfigured()).thenReturn(true);
        when(properties.keyId()).thenReturn("rzp_test_key");
        when(paymentOrderRepository.findByIdempotencyKey("checkout-key")).thenReturn(Optional.of(order));

        var response = service.createOrder(2L, new CreatePaymentOrderRequest("checkout-key"));

        assertThat(response.getPaymentOrderId()).isEqualTo(1L);
        verifyNoInteractions(gateway, cartRepository);
    }

    @Test
    void verifyMarksOrderPaidAndFulfilsItOnce() {
        when(properties.isConfigured()).thenReturn(true);
        when(paymentOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(paymentTransactionRepository.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.empty());
        when(fulfillmentService.fulfill(order)).thenReturn(
                new PaymentFulfillmentService.FulfillmentResult(List.of(9L), List.of(), 10));

        var response = service.verify(2L,
                new VerifyPaymentRequest(1L, "pay_1", "signature"));

        assertThat(response.getStatus()).isEqualTo(PaymentOrder.Status.PAID);
        assertThat(response.getPurchaseTransactionIds()).containsExactly(9L);
        assertThat(order.getStatus()).isEqualTo(PaymentOrder.Status.PAID);
        verify(paymentTransactionRepository).save(argThat(tx ->
                tx.getStatus() == PaymentTransaction.Status.CAPTURED));
        verify(fulfillmentService).fulfill(order);
    }

    @Test
    void verifyRecordsFailedSignatureAttemptAndDoesNotFulfil() {
        when(properties.isConfigured()).thenReturn(true);
        when(paymentOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        doThrow(new PaymentVerificationException("bad signature"))
                .when(signatureVerifier).verifyPaymentSignature(any(), any(), any());

        assertThatThrownBy(() -> service.verify(2L,
                new VerifyPaymentRequest(1L, "pay_1", "bad")))
                .isInstanceOf(PaymentVerificationException.class);

        assertThat(order.getStatus()).isEqualTo(PaymentOrder.Status.FAILED);
        verify(paymentTransactionRepository).save(argThat(tx ->
                tx.getStatus() == PaymentTransaction.Status.FAILED));
        verifyNoInteractions(fulfillmentService);
    }

    @Test
    void webhookEventsAreProcessedOnlyOnce() {
        String payload = """
                {"id":"evt_1","event":"payment.captured","payload":{"payment":{"entity":{
                "id":"pay_1","order_id":"order_1","method":"upi"}}}}
                """;
        when(webhookEventRepository.existsById("evt_1")).thenReturn(false, true);
        when(paymentOrderRepository.findByRazorpayOrderIdForUpdate("order_1")).thenReturn(Optional.of(order));
        when(paymentTransactionRepository.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.empty());

        service.processWebhook(payload, "signature");
        service.processWebhook(payload, "signature");

        assertThat(order.getStatus()).isEqualTo(PaymentOrder.Status.PAID);
        verify(fulfillmentService).fulfill(order);
        verify(webhookEventRepository, times(1)).save(any());
    }

    @Test
    void createOrderPricesRentFromRentRateTimesRentDays() {
        Product product = Product.builder()
                .productId(5L)
                .title("Dune")
                .isAvailable(true)
                .isRentable(true)
                .rentRate(new BigDecimal("3.00"))
                .minRentDays(2)
                .build();
        Cart cart = Cart.builder().cartId(1L).userId(2L).build();
        CartItem item = CartItem.builder()
                .cartItemId(1L)
                .cart(cart)
                .product(product)
                .intent(CartItem.Intent.RENT)
                .rentDays(4)
                .build();

        when(properties.isConfigured()).thenReturn(true);
        when(properties.currency()).thenReturn("INR");
        when(properties.orderTtl()).thenReturn(Duration.ofMinutes(15));
        when(paymentOrderRepository.findByIdempotencyKey("rent-key")).thenReturn(Optional.empty());
        when(paymentOrderRepository.existsByUserIdAndStatusInAndExpiresAtAfter(eq(2L), any(), any()))
                .thenReturn(false);
        when(cartRepository.findByUserId(2L)).thenReturn(Optional.of(cart));
        when(cartItemRepository.findByCart_CartId(1L)).thenReturn(List.of(item));
        when(gateway.createOrder(anyString(), eq(1200L), eq("INR")))
                .thenReturn(new RazorpayGateway.CreatedOrder("order_rent", 1200L, "INR", "created"));
        when(paymentOrderRepository.save(any(PaymentOrder.class))).thenAnswer(invocation -> {
            PaymentOrder saved = invocation.getArgument(0);
            saved.setPaymentOrderId(10L);
            return saved;
        });

        var response = service.createOrder(2L, new CreatePaymentOrderRequest("rent-key"));

        assertThat(response.getAmountPaise()).isEqualTo(1200L);
        verify(paymentOrderItemRepository).saveAll(argThat(items -> {
            List<PaymentOrderItem> saved = StreamSupport.stream(items.spliterator(), false).toList();
            return saved.size() == 1
                    && saved.get(0).getKind() == PaymentOrderItem.Kind.RENT
                    && saved.get(0).getUnitAmount().compareTo(new BigDecimal("12.00")) == 0;
        }));
    }
}
