package com.bookworm.backend.exception;

public class PaymentConflictException extends PaymentException {

    public PaymentConflictException(String message) {
        super(message);
    }
}
