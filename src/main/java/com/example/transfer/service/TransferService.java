package com.example.transfer.service;

import com.example.account.model.Account;
import com.example.account.service.AccountService;
import com.example.security.CurrentUserService;
import com.example.transfer.dto.TransferRequest;
import com.example.transfer.entity.TransferEntity;
import com.example.transfer.entity.TransferIdempotencyEntity;
import com.example.transfer.exception.IdempotencyConflictException;
import com.example.transfer.exception.InsufficientFundsException;
import com.example.transfer.exception.InvalidAccountTransferException;
import com.example.transfer.exception.TransferNotFoundException;
import com.example.transfer.model.Transfer;
import com.example.transfer.repository.TransferIdempotencyRepository;
import com.example.transfer.repository.TransferRepository;
import com.example.user.entity.UserEntity;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

/**
 * Coordinates fund transfers, source-account authorization, ordered locking
 * and persistent idempotency. AccountService manages account access and balances.
 */
@Service
public class TransferService {

    private static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);

    private final AccountService accountService;
    private final TransferRepository transferRepository;
    private final TransferIdempotencyRepository idempotencyRepository;
    private final CurrentUserService currentUserService;

    public TransferService(
            AccountService accountService,
            TransferRepository transferRepository,
            TransferIdempotencyRepository idempotencyRepository,
            CurrentUserService currentUserService) {

        this.accountService = accountService;
        this.transferRepository = transferRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.currentUserService = currentUserService;
    }

    /**
     * Executes an authorized transfer or returns the result of an identical retry.
     * Reservation, balance updates and transfer recording are atomic.
     *
     * Limitations: competing requests may wait; expired keys remain blocked until
     * cleanup, after which a retry can create a new transfer.
     */
    @Transactional
    public Transfer transfer(String idempotencyKey, TransferRequest request) {

        if (request.fromAccountId().equals(request.toAccountId())){
            throw new InvalidAccountTransferException(
                    "Sender and recipient accounts must be different"
            );
        }

        UserEntity currentUser = currentUserService.getCurrentUser();

        // Authorize before reservation: retries bypass account locking.
        accountService.verifyAccountOwnership(
                request.fromAccountId(),
                currentUser.getId()
        );

        String fingerprint = generateFingerprint(request);
        Instant now = Instant.now();

        // Atomically claim the key using PostgreSQL's UNIQUE constraint.
        // 1 = reserved successfully; 0 = key already exists.
        int reserved = idempotencyRepository.reserveKey(
                idempotencyKey,
                fingerprint,
                now,
                now.plus(IDEMPOTENCY_TTL),
                currentUser.getId()
        );

        if(reserved == 0) {
           return handleExistingIdempotencyKey(
                   idempotencyKey,
                   fingerprint,
                   currentUser.getId());
        }

        List<Account> lockedAccounts = getLockedAccounts(
                request.fromAccountId(),
                request.toAccountId(),
                currentUser.getId()
        );

        Account sender = lockedAccounts.get(0);
        Account recipient = lockedAccounts.get(1);

        validateSufficientFunds(sender, request.amount());

        updateBalances(sender, recipient, request.amount());

        Transfer transfer = createTransferRecord(request);

        // Complete the existing reservation instead of inserting another record.
        completeIdempotencyReservation(
                idempotencyKey,
                transfer.id(),
                currentUser.getId());

        return transfer;
    }

    /**
     * Retrieves a transfer involving an account owned by the current user.
     * Returns 404 for nonexistent or unauthorized transfers.
     */
    public Transfer getTransferById(Long id){

        Long userId = currentUserService.getCurrentUser().getId();

        TransferEntity entity = transferRepository
                .findByIdAndParticipant(id, userId)
                .orElseThrow(() -> new TransferNotFoundException(id));

        return toDomain(entity);
    }

    /**
     * Returns incoming and outgoing transfers involving the user's accounts.
     */
    public List<Transfer> getAllTransfers(){

        Long userId = currentUserService.getCurrentUser().getId();

        return transferRepository.findAllByParticipant(userId)
                .stream()
                .map(this::toDomain)
                .sorted(Comparator.comparing(Transfer::id))
                .toList();
    }

    /**
     *
     * Handles retries when the idempotency key is already reserved.
     */
    private Transfer handleExistingIdempotencyKey(
            String idempotencyKey,
            String fingerprint,
            Long userId) {

        TransferIdempotencyEntity record = idempotencyRepository
                .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Existing idempotency reservation could not be found"
                ));

        if (!Instant.now().isBefore(record.getExpiresAt())) {
            throw new IdempotencyConflictException(
                    "Idempotency key has expired and cannot currently be reused"
            );
        }

        if (!record.getRequestFingerprint().equals(fingerprint)) {
            throw new IdempotencyConflictException(
                    "Idempotency key already used with different request data"
            );
        }

        // A committed reservation should reference a completed transfer.
        if (record.getTransferId() == null) {
            throw new IllegalStateException(
                    "Idempotency record has no completed transfer"
            );
        }

        return getTransferById(record.getTransferId());
    }

    /** Completes the existing reservation; dirty checking persists the change. */
    private void completeIdempotencyReservation(
            String idempotencyKey,
            Long transferId,
            Long userId) {

        TransferIdempotencyEntity record = idempotencyRepository
                .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Reserved idempotency key not found"
                ));

        record.complete(transferId);

    }

    /**
     * Locks accounts in ascending ID order to reduce deadlock risk, checking
     * ownership only for the sender. Returns them in sender/recipient order.
     * Locks are held until the enclosing transaction ends.
     */
    private List<Account> getLockedAccounts(
            Long fromAccountId,
            Long toAccountId,
            Long userId) {

        Long firstId = Math.min(fromAccountId, toAccountId);
        Long secondId = Math.max(fromAccountId, toAccountId);

        Account first = firstId.equals(fromAccountId)
                ? accountService.getOwnedAccountByIdForUpdate(firstId, userId)
                : accountService.getAccountByIdForUpdate(firstId);

        Account second = secondId.equals(fromAccountId)
                ? accountService.getOwnedAccountByIdForUpdate(secondId, userId)
                : accountService.getAccountByIdForUpdate(secondId);

        return fromAccountId.equals(firstId)
                ? List.of(first, second)
                : List.of(second, first);
    }

    private void validateSufficientFunds(Account sender, BigDecimal amount) {
        if (sender.balance().compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    "Account " + sender.id() + " has insufficient funds"
            );
        }
    }

    private void updateBalances(Account sender, Account recipient, BigDecimal amount) {

        BigDecimal senderBalance = sender.balance().subtract(amount);
        BigDecimal recipientBalance = recipient.balance().add(amount);

        Account updatedSender = new Account(
                sender.id(),
                sender.ownerName(),
                senderBalance
        );

        Account updatedRecipient = new Account(
                recipient.id(),
                recipient.ownerName(),
                recipientBalance
        );

        accountService.updateAccount(updatedSender);
        accountService.updateAccount(updatedRecipient);
    }


    private Transfer createTransferRecord(TransferRequest request){

        TransferEntity entity = new TransferEntity(
                request.fromAccountId(),
                request.toAccountId(),
                request.amount(),
                Instant.now()
        );

        TransferEntity savedTransfer = transferRepository.save(entity);

        return toDomain(savedTransfer);
    }

    private Transfer toDomain(TransferEntity entity) {
        return new Transfer(
                entity.getId(),
                entity.getFromAccountId(),
                entity.getToAccountId(),
                entity.getAmount(),
                entity.getCreatedAt()
        );
    }

    /**
     * Fingerprints sender, recipient and amount; normalizes decimal scale so
     * equivalent amounts (100.0 and 100.00) produce the same hash.
     */
    private String generateFingerprint(TransferRequest request) {

        String amount = request.amount()
                .stripTrailingZeros()
                .toPlainString();

        String normalized = request.fromAccountId()
                + "|" + request.toAccountId()
                + "|" + amount;

        return sha256(normalized);
    }

    private String sha256(String input){

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    input.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

}
