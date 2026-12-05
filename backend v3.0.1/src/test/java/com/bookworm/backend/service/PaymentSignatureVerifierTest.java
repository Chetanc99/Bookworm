package com.bookworm.backend.service;

import com.bookworm.backend.config.RazorpayProperties;
import com.bookworm.backend.exception.PaymentVerificationException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentSignatureVerifierTest {

    private final RazorpayProperties properties = new RazorpayProperties(
            "rzp_test_key", "test_secret", "webhook_secret", "INR",
            "https://api.razorpay.com/v1", Duration.ofSeconds(10), Duration.ofMinutes(15));

    private final PaymentSignatureVerifier verifier = new PaymentSignatureVerifier(properties);

    @Test
    void acceptsValidPaymentSignature() {
        assertThatCode(() -> verifier.verifyPaymentSignature(
                "order_123", "payment_456",
                "8645f6a675e43b790c59e92c9e4b78de7448b6c75eda2dc243ac7cb6417695b2"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsTamperedPaymentSignature() {
        assertThatThrownBy(() -> verifier.verifyPaymentSignature(
                "order_123", "payment_456", "0".repeat(64)))
                .isInstanceOf(PaymentVerificationException.class);
    }

    @Test
    void acceptsValidWebhookSignature() {
        assertThatCode(() -> verifier.verifyWebhookSignature(
                "test-payload",
                "dfc553ffe5382ab1112f0e64b2ffd9efbeade5832bc52bd831a985421c0336b3"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsMalformedSignature() {
        assertThatThrownBy(() -> verifier.verifyPaymentSignature("order_123", "payment_456", "not-a-signature"))
                .isInstanceOf(PaymentVerificationException.class);
    }
}
