package com.bookworm.backend.service;

import com.bookworm.backend.config.RazorpayProperties;
import com.bookworm.backend.exception.PaymentException;
import com.bookworm.backend.exception.PaymentVerificationException;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class PaymentSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final RazorpayProperties properties;

    public PaymentSignatureVerifier(RazorpayProperties properties) {
        this.properties = properties;
    }

    public void verifyPaymentSignature(String orderId, String paymentId, String signature) {
        requireConfigured(properties.keySecret(), "Payment verification is not configured");
        verify(orderId + "|" + paymentId, signature, properties.keySecret(),
                "Payment signature verification failed");
    }

    public void verifyWebhookSignature(String payload, String signature) {
        requireConfigured(properties.webhookSecret(), "Webhook verification is not configured");
        verify(payload, signature, properties.webhookSecret(), "Webhook signature verification failed");
    }

    private void verify(String message, String signature, String secret, String failureMessage) {
        if (signature == null || signature.isBlank() || !signature.matches("(?i)[0-9a-f]{64}")) {
            throw new PaymentVerificationException(failureMessage);
        }
        String expected = HexFormat.of().formatHex(hmac(message, secret));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8))) {
            throw new PaymentVerificationException(failureMessage);
        }
    }

    private byte[] hmac(String message, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new PaymentException("Unable to compute payment signature", ex);
        }
    }

    private void requireConfigured(String secret, String message) {
        if (secret == null || secret.isBlank()) {
            throw new PaymentException(message);
        }
    }
}
