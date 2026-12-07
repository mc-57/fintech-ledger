package com.example.transfer.repository;

import com.example.transfer.entity.TransferEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Provides persistence and ownership-scoped retrieval
 * of completed transfer records.
 */
public interface TransferRepository extends JpaRepository<TransferEntity, Long> {

    @Query("""
            SELECT t FROM TransferEntity t
            WHERE EXISTS (
                SELECT 1 FROM AccountEntity a
                WHERE a.user.id = :userId
                  AND (a.id = t.fromAccountId OR a.id = t.toAccountId)
            )
            """)
    List<TransferEntity> findAllByParticipant(
            @Param("userId") Long userId);

    @Query("""
            SELECT t FROM TransferEntity t
            WHERE t.id = :id
              AND EXISTS (
                  SELECT 1 FROM AccountEntity a
                  WHERE a.user.id = :userId
                    AND (a.id = t.fromAccountId OR a.id = t.toAccountId)
              )
            """)
    Optional<TransferEntity> findByIdAndParticipant(
            @Param("id") Long id,
            @Param("userId") Long userId);
}