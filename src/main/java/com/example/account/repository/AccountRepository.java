package com.example.account.repository;

import com.example.account.entity.AccountEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Provides account persistence, ownership-scoped queries
 * and pessimistic locking for concurrent balance updates.
 */
public interface AccountRepository extends JpaRepository<AccountEntity, Long> {

    // ===== Ownership-scoped queries =====

    List<AccountEntity> findAllByUser_Id(Long userId);

    Optional<AccountEntity> findByIdAndUser_Id(Long id, Long userId);

    // Avoid loading the account entity before acquiring transfer locks.
    boolean existsByIdAndUser_Id(Long id, Long userId);


    // ===== Pessimistic locking queries =====
    // Both methods require an active transaction.

    /**
     * Locks an account without checking ownership.
     * Used for transfer recipients; authorization is handled separately.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AccountEntity a WHERE a.id = :id")
    Optional<AccountEntity> findByIdForUpdate(@Param("id") Long id);

    /**
     * Verifies ownership and locks the account in a single query.
     * Used for deposits and transfer source accounts.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT a FROM AccountEntity a
            WHERE a.id = :id
              AND a.user.id = :userId
            """)
    Optional<AccountEntity> findOwnedAccountForUpdate(
            @Param("id") Long id,
            @Param("userId") Long userId);
}