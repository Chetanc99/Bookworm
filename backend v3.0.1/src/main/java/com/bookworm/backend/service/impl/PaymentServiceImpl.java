package com.bookworm.backend.service.impl;

import com.bookworm.backend.config.RazorpayProperties;
import com.bookworm.backend.dto.request.CreatePaymentOrderRequest;
import com.bookworm.backend.dto.request.VerifyPaymentRequest;
import com.bookworm.backend.dto.response.PaymentOrderItemResponse;
import com.bookworm.backend.dto.response.PaymentOrderResponse;
import com.bookworm.backend.dto.response.PaymentVerificationResponse;
import com.bookworm.backend.entity.Cart;
import com.bookworm.backend.entity.CartItem;
import com.bookworm.backend.entity.PaymentOrder;
import com.bookworm.backend.entity.PaymentOrderItem;
import com.bookworm.backend.entity.PaymentTransaction;
import com.bookworm.backend.entity.PaymentWebhookEvent;
import com.bookworm.backend.entity.Product;
import com.bookworm.backend.exception.PaymentConflictException;
import com.bookworm.backend.exception.PaymentException;
import com.bookworm.backend.exception.PaymentGatewayException;
import com.bookworm.backend.exception.PaymentVerificationException;
import com.bookworm.backend.exception.ResourceNotFoundException;
import com.bookworm.backend.repository.CartItemRepository;
import com.bookworm.backend.repository.CartRepository;
import com.bookworm.backend.repository.PaymentOrderItemRepository;
import com.bookworm.backend.repository.PaymentOrderRepository;
import com.bookworm.backend.repository.PaymentTransactionRepository;
import com.bookworm.backend.repository.PaymentWebhookEventRepository;
import com.bookworm.backend.repository.PurchaseTransactionRepository;
import com.bookworm.backend.repository.RentTransactionRepository;
import com.bookworm.backend.service.AcquisitionEligibilityService;
import com.bookworm.backend.service.PaymentFulfillmentService;
import com.bookworm.backend.service.PaymentService;
import com.bookworm.backend.service.PaymentSignatureVerifier;
import com.bookworm.backend.service.RazorpayGateway;
import com.bookworm.backend.util.MoneyUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private static final List<PaymentOrder.Status> ACTIVE_STATUSES =
            List.of(PaymentOrder.Status.CREATED, PaymentOrder.Status.ATTEMPTED, PaymentOrder.Status.PENDING);

    private final RazorpayProperties properties;
    private final RazorpayGateway gateway;
    private final PaymentSignatureVerifier signatureVerifier;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final PaymentOrderRepository paymentOrderRepository;
    private final PaymentOrderItemRepository paymentOrderItemRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final PurchaseTransactionRepository purchaseTransactionRepository;
    private final RentTransactionRepository rentTransactionRepository;
    private final AcquisitionEligibilityService acquisitionEligibilityService;
    private final PaymentFulfillmentService fulfillmentService;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public PaymentOrderResponse createOrder(Long userId, CreatePaymentOrderRequest request) {
        requireConfiguration();
        String idempotencyKey = request.getIdempotencyKey();
        LocalDateTime now = LocalDateTime.now();

        var existingOrder = paymentOrderRepository.findByIdempotencyKey(idempotencyKey);
        if (existingOrder.isPresent()) {
            PaymentOrder existing = existingOrder.get();
            if (!existing.getUserId().equals(userId)) {
                throw new PaymentConflictException("This checkout request has already been used");
            }
            if (existing.getStatus() == PaymentOrder.Status.PAID) {
                throw new PaymentConflictException("This checkout has already been paid");
            }
            if (existing.isPayable() && existing.getExpiresAt().isAfter(now)) {
                return toResponse(existing);
            }
            throw new PaymentConflictException("This checkout request has expired - start a new checkout");
        }

        if (paymentOrderRepository.existsByUserIdAndStatusInAndExpiresAtAfter(userId, ACTIVE_STATUSES, now)) {
            throw new PaymentConflictException("A payment is already in progress for this cart");
        }

        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Cart is empty - nothing to check out"));
        List<CartItem> cartItems = cartItemRepository.findByCart_CartId(cart.getCartId());
        if (cartItems.isEmpty()) {
            throw new IllegalArgumentException("Cart is empty - nothing to check out");
        }

        List<PendingLine> lines = cartItems.stream()
                .map(item -> validateAndPrice(userId, item))
                .toList();
        BigDecimal total = lines.stream().map(PendingLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long amountPaise = MoneyUtil.toPaise(total);
        String currency = properties.currency() == null || properties.currency().isBlank()
                ? "INR" : properties.currency().toUpperCase();

        String receipt = "bo_" + idempotencyKey.substring(0, Math.min(32, idempotencyKey.length()));
        RazorpayGateway.CreatedOrder created = gateway.createOrder(receipt, amountPaise, currency);
        if (created.amountPaise() != amountPaise || !currency.equalsIgnoreCase(created.currency())) {
            throw new PaymentGatewayException("Payment gateway returned an unexpected order amount or currency");
        }

        PaymentOrder order = paymentOrderRepository.save(PaymentOrder.builder()
                .userId(userId)
                .razorpayOrderId(created.id())
                .idempotencyKey(idempotencyKey)
                .amountPaise(amountPaise)
                .currency(currency)
                .status(PaymentOrder.Status.ATTEMPTED)
                .attemptCount(1)
                .expiresAt(now.plus(properties.orderTtl()))
                .build());

        for (PendingLine line : lines) {
            PaymentOrderItem item = PaymentOrderItem.builder()
                    .paymentOrder(order)
                    .product(line.product())
                    .kind(line.kind())
                    .rentDays(line.rentDays())
                    .unitAmount(line.amount())
                    .build();
            order.getItems().add(item);
        }
        paymentOrderItemRepository.saveAll(order.getItems());

        return toResponse(order);
    }

    @Override
    @Transactional(noRollbackFor = PaymentVerificationException.class)
    public PaymentVerificationResponse verify(Long userId, VerifyPaymentRequest request) {
        requireConfiguration();
        PaymentOrder order = findOwnedForUpdate(userId, request.getPaymentOrderId());

        if (order.getStatus() == PaymentOrder.Status.PAID) {
            return verificationResponse(order);
        }
        if (!order.isPayable()) {
            throw new PaymentConflictException("This payment order can no longer be verified");
        }
        if (order.getExpiresAt().isBefore(LocalDateTime.now())) {
            order.setStatus(PaymentOrder.Status.EXPIRED);
            throw new PaymentConflictException("This payment order has expired - start a new checkout");
        }

        try {
            signatureVerifier.verifyPaymentSignature(
                    order.getRazorpayOrderId(), request.getRazorpayPaymentId(), request.getRazorpaySignature());
        } catch (PaymentVerificationException ex) {
            order.setStatus(PaymentOrder.Status.FAILED);
            order.setFailureReason("Signature verification failed");
            recordTransaction(order, request.getRazorpayPaymentId(), PaymentTransaction.Status.FAILED,
                    null, "SIGNATURE_MISMATCH", "Payment signature verification failed");
            throw ex;
        }

        markPaid(order, request.getRazorpayPaymentId());
        recordTransaction(order, request.getRazorpayPaymentId(), PaymentTransaction.Status.CAPTURED,
                null, null, null);

        PaymentFulfillmentService.FulfillmentResult result = fulfillmentService.fulfill(order);
        return PaymentVerificationResponse.builder()
                .paymentOrderId(order.getPaymentOrderId())
                .razorpayPaymentId(request.getRazorpayPaymentId())
                .status(order.getStatus())
                .purchaseTransactionIds(result.purchaseTransactionIds())
                .rentTransactionIds(result.rentTransactionIds())
                .loyaltyPointsEarned(result.loyaltyPointsEarned())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentOrderResponse getOrder(Long userId, Long paymentOrderId) {
        return toResponse(findOwned(userId, paymentOrderId));
    }

    @Override
    @Transactional
    public PaymentOrderResponse retry(Long userId, Long paymentOrderId) {
        PaymentOrder order = findOwnedForUpdate(userId, paymentOrderId);
        if (order.getStatus() == PaymentOrder.Status.PAID) {
            throw new PaymentConflictException("This payment order has already been paid");
        }
        if (paymentTransactionRepository.existsByPaymentOrder_PaymentOrderIdAndStatus(
                order.getPaymentOrderId(), PaymentTransaction.Status.CAPTURED)) {
            throw new PaymentConflictException("A captured payment already exists for this order");
        }

        order.setStatus(PaymentOrder.Status.ATTEMPTED);
        order.setAttemptCount(order.getAttemptCount() + 1);
        order.setExpiresAt(LocalDateTime.now().plus(properties.orderTtl()));
        order.setFailureReason(null);
        return toResponse(order);
    }

    @Override
    @Transactional
    public void processWebhook(String payload, String signature) {
        signatureVerifier.verifyWebhookSignature(payload, signature);

        JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (IOException ex) {
            throw new PaymentException("Invalid webhook payload", ex);
        }

        String eventId = root.path("id").asText();
        if (eventId.isBlank()) {
            throw new PaymentException("Webhook event is missing an id");
        }
        if (webhookEventRepository.existsById(eventId)) {
            return;
        }

        String eventType = root.path("event").asText();
        webhookEventRepository.save(PaymentWebhookEvent.builder()
                .eventId(eventId)
                .eventType(eventType)
                .payload(payload)
                .status(PaymentWebhookEvent.Status.PROCESSED)
                .build());

        try {
            handleWebhook(root, eventType);
        } catch (RuntimeException ex) {
            webhookEventRepository.deleteById(eventId);
            throw ex;
        }
    }

    private void handleWebhook(JsonNode root, String eventType) {
        JsonNode payment = root.path("payload").path("payment").path("entity");
        String razorpayOrderId = payment.path("order_id").asText(null);
        if (razorpayOrderId == null || razorpayOrderId.isBlank()) {
            razorpayOrderId = root.path("payload").path("order").path("entity").path("id").asText(null);
        }
        if (razorpayOrderId == null || razorpayOrderId.isBlank()) {
            return;
        }

        PaymentOrder order = paymentOrderRepository.findByRazorpayOrderIdForUpdate(razorpayOrderId)
                .orElse(null);
        if (order == null || order.getStatus() == PaymentOrder.Status.PAID) {
            return;
        }

        String paymentId = payment.path("id").asText(null);
        switch (eventType) {
            case "payment.captured", "order.paid" -> {
                if (!order.isPayable()) {
                    return;
                }
                markPaid(order, paymentId);
                recordTransaction(order, paymentId, PaymentTransaction.Status.CAPTURED,
                        payment.path("method").asText(null), null, null);
                fulfillmentService.fulfill(order);
            }
            case "payment.failed" -> {
                order.setStatus(PaymentOrder.Status.FAILED);
                order.setFailureReason(payment.path("error_code").asText("Payment failed"));
                recordTransaction(order, paymentId, PaymentTransaction.Status.FAILED,
                        payment.path("method").asText(null),
                        payment.path("error_code").asText(null),
                        payment.path("error_description").asText(null));
            }
            case "payment.pending" -> {
                order.setStatus(PaymentOrder.Status.PENDING);
                recordTransaction(order, paymentId, PaymentTransaction.Status.PENDING,
                        payment.path("method").asText(null), null, null);
            }
            default -> log.debug("Ignoring Razorpay event {} for order {}", eventType, razorpayOrderId);
        }
    }

    private PendingLine validateAndPrice(Long userId, CartItem item) {
        Product product = item.getProduct();
        if (!Boolean.TRUE.equals(product.getIsAvailable())) {
            throw new IllegalArgumentException("Product '" + product.getTitle() + "' is no longer available");
        }

        if (item.getIntent() == CartItem.Intent.RENT) {
            if (!Boolean.TRUE.equals(product.getIsRentable())) {
                throw new IllegalArgumentException("Product '" + product.getTitle() + "' is no longer available for rent");
            }
            Integer rentDays = item.getRentDays();
            if (rentDays == null || (product.getMinRentDays() != null && rentDays < product.getMinRentDays())) {
                throw new IllegalArgumentException("Invalid rentDays for product '" + product.getTitle() + "'");
            }
            BigDecimal rate = product.getRentRate() != null ? product.getRentRate() : BigDecimal.ZERO;
            acquisitionEligibilityService.validate(userId, product.getProductId(),
                    AcquisitionEligibilityService.AcquisitionType.RENT);
            return new PendingLine(product, PaymentOrderItem.Kind.RENT, rentDays,
                    rate.multiply(BigDecimal.valueOf(rentDays)));
        }

        acquisitionEligibilityService.validate(userId, product.getProductId(),
                AcquisitionEligibilityService.AcquisitionType.PURCHASE);
        BigDecimal price = product.getPrice();
        if (price == null || price.signum() <= 0) {
            throw new IllegalArgumentException("Product '" + product.getTitle() + "' has no valid price");
        }
        return new PendingLine(product, PaymentOrderItem.Kind.PURCHASE, null, price);
    }

    private void markPaid(PaymentOrder order, String paymentId) {
        order.setStatus(PaymentOrder.Status.PAID);
        order.setPaidAt(LocalDateTime.now());
        order.setFailureReason(null);
        order.setPaidByPaymentId(paymentId);
    }

    private void recordTransaction(PaymentOrder order, String paymentId, PaymentTransaction.Status status,
                                   String method, String errorCode, String errorDescription) {
        if (paymentId != null && paymentId.isBlank()) {
            paymentId = null;
        }
        if (paymentId != null && paymentTransactionRepository.findByRazorpayPaymentId(paymentId).isPresent()) {
            return;
        }
        paymentTransactionRepository.save(PaymentTransaction.builder()
                .paymentOrder(order)
                .razorpayOrderId(order.getRazorpayOrderId())
                .razorpayPaymentId(paymentId)
                .status(status)
                .amountPaise(order.getAmountPaise())
                .method(method)
                .errorCode(errorCode)
                .errorDescription(errorDescription)
                .build());
    }

    private PaymentOrder findOwned(Long userId, Long paymentOrderId) {
        PaymentOrder order = paymentOrderRepository.findById(paymentOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("PaymentOrder", "payment_order_id", paymentOrderId));
        if (!order.getUserId().equals(userId)) {
            throw new ResourceNotFoundException("PaymentOrder", "payment_order_id", paymentOrderId);
        }
        return order;
    }

    private PaymentOrder findOwnedForUpdate(Long userId, Long paymentOrderId) {
        PaymentOrder order = paymentOrderRepository.findByIdForUpdate(paymentOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("PaymentOrder", "payment_order_id", paymentOrderId));
        if (!order.getUserId().equals(userId)) {
            throw new ResourceNotFoundException("PaymentOrder", "payment_order_id", paymentOrderId);
        }
        return order;
    }

    private PaymentOrderResponse toResponse(PaymentOrder order) {
        List<PaymentOrderItemResponse> items = order.getItems().stream()
                .map(PaymentOrderItemResponse::from)
                .toList();
        return PaymentOrderResponse.from(order, properties.keyId(), items);
    }

    private PaymentVerificationResponse verificationResponse(PaymentOrder order) {
        String paymentId = paymentTransactionRepository
                .findByPaymentOrder_PaymentOrderIdAndStatus(
                        order.getPaymentOrderId(), PaymentTransaction.Status.CAPTURED)
                .stream()
                .map(PaymentTransaction::getRazorpayPaymentId)
                .findFirst()
                .orElse(null);
        return PaymentVerificationResponse.builder()
                .paymentOrderId(order.getPaymentOrderId())
                .razorpayPaymentId(paymentId)
                .status(order.getStatus())
                .purchaseTransactionIds(purchaseTransactionRepository.findByPaymentOrderId(order.getPaymentOrderId())
                        .stream().map(tx -> tx.getPurchaseTransactionId()).toList())
                .rentTransactionIds(rentTransactionRepository.findByPaymentOrderId(order.getPaymentOrderId())
                        .stream().map(tx -> tx.getRentTransactionId()).toList())
                .loyaltyPointsEarned(0)
                .build();
    }

    private void requireConfiguration() {
        if (!properties.isConfigured()) {
            throw new PaymentException("Razorpay is not configured on this server");
        }
    }

    private record PendingLine(Product product, PaymentOrderItem.Kind kind,
                               Integer rentDays, BigDecimal amount) {
    }
}
