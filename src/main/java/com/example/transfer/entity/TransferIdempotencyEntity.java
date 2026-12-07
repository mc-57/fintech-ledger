package com.example.transfer.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Stores user-scoped idempotency reservations and their transfer results.
 * Supports safe retries without executing the same transfer twice
 * within the idempotency retention window.
 */
@Entity
@Table(
        name = "transfer_idempotency",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_idempotency_user_key",
                columnNames = {"user_id", "idempotency_key"}
        ))
public class TransferIdempotencyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idempotency_key", nullable = false,
            length = 128)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false,
            length = 64)
    private String requestFingerprint;

    @Column(name = "transfer_id")
    private Long transferId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    protected TransferIdempotencyEntity(){}

    public TransferIdempotencyEntity(
            String idempotencyKey,
            String requestFingerprint,
            Long transferId,
            Instant createdAt,
            Instant expiresAt,
            Long userId
    ) {
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.transferId = transferId;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.userId = userId;
    }

    public Long getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public Long getTransferId() { return transferId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Long getUserId() { return userId; }

    public void complete(Long transferId) { this.transferId = transferId; }

}
