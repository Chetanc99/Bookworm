package com.bookworm.backend.service;

/**
 * Shared acquisition gate backed by USER_SHELF. A permanent purchase blocks all further
 * acquisition; an active rent or library borrow blocks another time-boxed grant but allows
 * an upgrade to purchase. Expired grants impose no restriction.
 */
public interface AcquisitionEligibilityService {

    enum AcquisitionType {
        PURCHASE, RENT, BORROW
    }

    /** Throws IllegalArgumentException with a user-facing message when acquisition is not allowed. */
    void validate(Long userId, Long productId, AcquisitionType type);
}
