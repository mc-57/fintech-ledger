package com.example.transfer.repository;

import com.example.transfer.entity.TransferIdempotencyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface TransferIdempotencyRepository
        extends JpaRepository<TransferIdempotencyEntity, Long> {

    Optional<TransferIdempotencyEntity> findByUserIdAndIdempotencyKey (
            Long userId,
            String idempotencyKey);

    @Modifying
    @Query("""
    DELETE FROM TransferIdempotencyEntity r
    WHERE r.expiresAt <= :now
    """)
    int deleteExpiredRecords(@Param("now") Instant now);

    /**
     * Atomically reserves an idempotency key within the user's scope.
     *
     * @return 1 if reserved successfully, or 0 if the key already exists
     *         for the same user.
     */
    @Modifying
    @Query(value = """
        INSERT INTO transfer_idempotency
            (idempotency_key, request_fingerprint, created_at, expires_at, user_id)
        VALUES (:key, :fingerprint, :createdAt, :expiresAt, :userId)
        ON CONFLICT (user_id, idempotency_key) DO NOTHING
        """, nativeQuery = true)
    int reserveKey(
            @Param("key") String key,
            @Param("fingerprint") String fingerprint,
            @Param("createdAt") Instant createdAt,
            @Param("expiresAt") Instant expiresAt,
            @Param("userId") Long userId
    );
}
