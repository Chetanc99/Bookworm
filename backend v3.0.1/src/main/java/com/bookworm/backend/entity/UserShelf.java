package com.bookworm.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * A user's current reading shelf. Purchases are permanent (expires_at null);
 * rentals and library loans have an expiry and are removed by cleanup.
 * source + source_reference_id trace each grant back to its transaction.
 */
@Entity
@Table(name = "USER_SHELF")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserShelf {

    public enum Source {
        PURCHASE, RENT, LIBRARY
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_shelf_id")
    private Long userShelfId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private Source source;

    @Column(name = "source_reference_id")
    private Long sourceReferenceId;

    // Null for PURCHASE (permanent access). Populated by Rent/Library flows.
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "acquired_at", nullable = false, updatable = false)
    private LocalDateTime acquiredAt;

    @PrePersist
    protected void onCreate() {
        acquiredAt = LocalDateTime.now();
    }
}
