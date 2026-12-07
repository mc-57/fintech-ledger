package com.example.account.service;

import com.example.account.dto.CreateAccountRequest;
import com.example.account.dto.DepositRequest;
import com.example.account.entity.AccountEntity;
import com.example.account.exception.AccountNotFoundException;
import com.example.account.model.Account;
import com.example.account.repository.AccountRepository;
import com.example.security.CurrentUserService;
import com.example.user.entity.UserEntity;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final CurrentUserService currentUserService;

    public AccountService(
            AccountRepository accountRepository,
            CurrentUserService currentUserService ) {

        this.accountRepository = accountRepository;
        this.currentUserService = currentUserService;
    }

    /** Creates a zero-balance account owned by the authenticated user. */
    @Transactional
    public Account createAccount(CreateAccountRequest request) {

        // Resolve the verified user who will own the new account.
        UserEntity currentUser = currentUserService.getCurrentUser();

        AccountEntity accountEntity = new AccountEntity(
                request.ownerName(),
                BigDecimal.ZERO,
                currentUser
        );

        AccountEntity savedAccount =
                accountRepository.save(accountEntity);

        return toDomain(savedAccount);
    }

    /**
     * Retrieves an owned account. Missing and unauthorized accounts both
     * produce AccountNotFoundException to avoid disclosing existence.
     */
    public Account getAccountById(Long id) {

        UserEntity currentUser = currentUserService.getCurrentUser();

        // Enforce account identity and ownership in the same query.
        AccountEntity accountEntity = accountRepository
                .findByIdAndUser_Id(id, currentUser.getId())
                .orElseThrow(() -> new AccountNotFoundException(id));

        return toDomain(accountEntity);
    }

    /** Lists only accounts owned by the authenticated user. */
    public List<Account> getAllAccounts(){

        UserEntity currentUser = currentUserService.getCurrentUser();

        // Retrieve only accounts owned by the authenticated user.
        List<AccountEntity> accountEntities =
                accountRepository.findAllByUser_Id(currentUser.getId());

        return accountEntities.stream()
                .map(this::toDomain)
                .sorted(Comparator.comparing(Account::id))
                .toList();
    }

    /**
     * Deposits funds into an account owned by the authenticated user.
     *
     * Authorization:
     * Ownership is enforced directly in the database query.
     * Returns 404 if the account does not exist or belongs to another user.
     *
     * Concurrency:
     * Pessimistic row-level locking prevents lost updates during
     * concurrent balance modifications.
     *
     * Transaction:
     * Maintains the database lock throughout the balance update
     * and releases it when the transaction commits or rolls back.
     *
     * Limitations: lock waits have no application-specific timeout handling;
     * deposits lack persistent history and idempotency protection.
     */
    @Transactional
    public Account deposit(Long accountId, DepositRequest request) {

        UserEntity currentUser = currentUserService.getCurrentUser();

        // Verify ownership and acquire the write lock in the same query.
        AccountEntity accountEntity = accountRepository
                .findOwnedAccountForUpdate(accountId, currentUser.getId())
                .orElseThrow(() -> new AccountNotFoundException(accountId));

        BigDecimal newBalance = accountEntity.getBalance().add(request.amount());

        accountEntity.updateBalance(newBalance);

        // Managed entity: dirty checking persists the balance at flush.
        return toDomain(accountEntity);
    }

    /**
     * Internal transfer balance update. The caller must authorize the source
     * and hold both account locks within the enclosing transaction.
     */
    public void updateAccount(Account account) {

        AccountEntity accountEntity = accountRepository.findById(account.id())
                .orElseThrow(() -> new AccountNotFoundException(account.id()));

        accountEntity.updateBalance(account.balance());

        accountRepository.save(accountEntity);
    }

    /**
     * Locks an account without checking ownership (e.g. transfer destination).
     * Requires an active transaction and caller-managed authorization.
     */
    public Account getAccountByIdForUpdate(Long id) {
        AccountEntity entity = accountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AccountNotFoundException(id));

        return toDomain(entity);
    }

    /** Locks an owned source account within the caller's transaction. */
    public Account getOwnedAccountByIdForUpdate(
            Long accountId, Long userId) {

        AccountEntity entity = accountRepository.findOwnedAccountForUpdate(accountId, userId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));

        return toDomain(entity);
    }

    /** Checks ownership without loading an entity before transfer locking. */
    public void verifyAccountOwnership(Long accountId, Long userId) {
        if (!accountRepository.existsByIdAndUser_Id(accountId, userId)) {
            throw new AccountNotFoundException(accountId);
        }
    }

    private Account toDomain(AccountEntity entity) {
        return new Account(
                entity.getId(),
                entity.getOwnerName(),
                entity.getBalance()
        );
    }
}
