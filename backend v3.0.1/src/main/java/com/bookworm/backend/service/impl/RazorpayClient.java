package com.bookworm.backend.service.impl;

import com.bookworm.backend.config.RazorpayProperties;
import com.bookworm.backend.exception.PaymentException;
import com.bookworm.backend.exception.PaymentGatewayException;
import com.bookworm.backend.service.RazorpayGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

@Component
@Slf4j
public class RazorpayClient implements RazorpayGateway {

    private static final int MAX_ATTEMPTS = 2;
    private static final Duration RETRY_DELAY = Duration.ofMillis(250);

    private final RazorpayProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public RazorpayClient(RazorpayProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout())
                .build();
    }

    @Override
    public CreatedOrder createOrder(String receipt, long amountPaise, String currency) {
        if (!properties.isConfigured()) {
            throw new PaymentException("Razorpay credentials are not configured");
        }

        String payload;
        try {
            payload = objectMapper.writeValueAsString(java.util.Map.of(
                    "amount", amountPaise,
                    "currency", currency,
                    "receipt", receipt,
                    "notes", java.util.Map.of("system", "bookworm")));
        } catch (IOException ex) {
            throw new PaymentGatewayException("Unable to build payment order request", ex);
        }

        String url = properties.apiBaseUrl().replaceAll("/$", "") + "/orders";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(properties.requestTimeout())
                .header("Authorization", "Basic " + basicAuth())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    return parseOrder(response.body());
                }
                if (response.statusCode() < 500 || attempt == MAX_ATTEMPTS) {
                    log.warn("Razorpay order creation failed with status {}", response.statusCode());
                    throw new PaymentGatewayException("Payment gateway rejected the order request");
                }
                log.warn("Razorpay returned {}, retrying order creation", response.statusCode());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new PaymentGatewayException("Payment order request was interrupted", ex);
            } catch (IOException ex) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new PaymentGatewayException("Payment gateway is unavailable", ex);
                }
                log.warn("Razorpay order request failed, retrying", ex);
            }
            try {
                Thread.sleep(RETRY_DELAY);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new PaymentGatewayException("Payment order request was interrupted", ex);
            }
        }
        throw new PaymentGatewayException("Payment gateway is unavailable");
    }

    private CreatedOrder parseOrder(String body) {
        try {
            JsonNode node = objectMapper.readTree(body);
            return new CreatedOrder(
                    node.path("id").asText(),
                    node.path("amount").asLong(),
                    node.path("currency").asText(),
                    node.path("status").asText());
        } catch (IOException ex) {
            throw new PaymentGatewayException("Payment gateway returned an invalid response", ex);
        }
    }

    private String basicAuth() {
        String credentials = properties.keyId() + ":" + properties.keySecret();
        return Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }
}
