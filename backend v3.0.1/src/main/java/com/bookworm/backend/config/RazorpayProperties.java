package com.bookworm.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "razorpay")
public record RazorpayProperties(
        String keyId,
        String keySecret,
        String webhookSecret,
        String currency,
        String apiBaseUrl,
        Duration requestTimeout,
        Duration orderTtl
) {
    public boolean isConfigured() {
        return hasText(keyId) && hasText(keySecret) && hasText(webhookSecret);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
