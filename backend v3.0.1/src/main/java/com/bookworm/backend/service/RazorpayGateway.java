package com.bookworm.backend.service;

public interface RazorpayGateway {

    record CreatedOrder(String id, long amountPaise, String currency, String status) {
    }

    CreatedOrder createOrder(String receipt, long amountPaise, String currency);
}
