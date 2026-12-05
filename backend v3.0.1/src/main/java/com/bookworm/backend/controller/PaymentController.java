package com.bookworm.backend.controller;

import com.bookworm.backend.dto.request.CreatePaymentOrderRequest;
import com.bookworm.backend.dto.request.VerifyPaymentRequest;
import com.bookworm.backend.dto.response.ApiResponse;
import com.bookworm.backend.dto.response.PaymentOrderResponse;
import com.bookworm.backend.dto.response.PaymentVerificationResponse;
import com.bookworm.backend.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/{userId}/payments")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Razorpay order creation, verification and retry")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/orders")
    @Operation(summary = "Create a Razorpay order for the items currently in the cart")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> createOrder(
            @PathVariable Long userId, @Valid @RequestBody CreatePaymentOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Payment order created", paymentService.createOrder(userId, request)));
    }

    @PostMapping("/verify")
    @Operation(summary = "Verify a Razorpay payment signature and fulfil the order")
    public ResponseEntity<ApiResponse<PaymentVerificationResponse>> verify(
            @PathVariable Long userId, @Valid @RequestBody VerifyPaymentRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Payment verified", paymentService.verify(userId, request)));
    }

    @GetMapping("/orders/{paymentOrderId}")
    @Operation(summary = "Get the current status of a payment order")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> getOrder(
            @PathVariable Long userId, @PathVariable Long paymentOrderId) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getOrder(userId, paymentOrderId)));
    }

    @PostMapping("/orders/{paymentOrderId}/retry")
    @Operation(summary = "Reopen a failed or expired payment order for another attempt")
    public ResponseEntity<ApiResponse<PaymentOrderResponse>> retry(
            @PathVariable Long userId, @PathVariable Long paymentOrderId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Payment order reopened", paymentService.retry(userId, paymentOrderId)));
    }
}
