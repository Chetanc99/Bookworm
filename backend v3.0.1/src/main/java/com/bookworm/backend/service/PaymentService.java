package com.bookworm.backend.service;

import com.bookworm.backend.dto.request.CreatePaymentOrderRequest;
import com.bookworm.backend.dto.request.VerifyPaymentRequest;
import com.bookworm.backend.dto.response.PaymentOrderResponse;
import com.bookworm.backend.dto.response.PaymentVerificationResponse;

public interface PaymentService {

    PaymentOrderResponse createOrder(Long userId, CreatePaymentOrderRequest request);

    PaymentVerificationResponse verify(Long userId, VerifyPaymentRequest request);

    PaymentOrderResponse getOrder(Long userId, Long paymentOrderId);

    PaymentOrderResponse retry(Long userId, Long paymentOrderId);

    void processWebhook(String payload, String signature);
}
