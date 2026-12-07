package com.example.transfer.service;

import com.example.account.entity.AccountEntity;
import com.example.account.exception.AccountNotFoundException;
import com.example.account.repository.AccountRepository;
import com.example.support.TestSecurityContext;
import com.example.transfer.dto.TransferRequest;
import com.example.transfer.exception.TransferNotFoundException;
import com.example.transfer.model.Transfer;
import com.example.transfer.repository.TransferIdempotencyRepository;
import com.example.transfer.repository.TransferRepository;
import com.example.user.entity.UserEntity;
import com.example.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class TransferAuthorizationIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16");

    @Autowired
    private TransferService transferService;

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private TransferIdempotencyRepository idempotencyRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    private UserEntity userOne;
    private UserEntity userTwo;
    private UserEntity userThree;

    private AccountEntity accountOne;
    private AccountEntity accountTwo;
    private AccountEntity accountThree;

    @BeforeEach
    void setUp() {
        userOne = createTestUser("Test User One");
        userTwo = createTestUser("Test User Two");
        userThree = createTestUser("Test User Three");

        accountOne = createTestAccount("Account One", userOne);
        accountTwo = createTestAccount("Account Two", userTwo);
        accountThree = createTestAccount("Account Three", userThree);

        TestSecurityContext.authenticate(userOne.getEmail());
    }

    @AfterEach
    void tearDown() {
        TestSecurityContext.clear();
    }

    @Test
    void shouldRejectTransferFromAnotherUsersAccount() {

        // ARRANGE
        String key = UUID.randomUUID().toString();

        TransferRequest request = new TransferRequest(
                accountTwo.getId(),
                accountOne.getId(),
                new BigDecimal("200.00")
        );

        long transfersBefore = transferRepository.count();

        // ACT & ASSERT: Reject unauthorized source account.
        assertThrows(
                AccountNotFoundException.class,
                () -> transferService.transfer(key, request)
        );

        // ASSERT: Neither balance was modified.
        BigDecimal senderBalance = accountRepository
                .findById(accountTwo.getId())
                .orElseThrow()
                .getBalance();

        BigDecimal recipientBalance = accountRepository
                .findById(accountOne.getId())
                .orElseThrow()
                .getBalance();

        assertEquals(0, senderBalance.compareTo(new BigDecimal("500.00")));
        assertEquals(0, recipientBalance.compareTo(new BigDecimal("500.00")));

        // ASSERT: No transfer or idempotency reservation was committed.
        assertEquals(transfersBefore, transferRepository.count());

        assertTrue(idempotencyRepository
                .findByUserIdAndIdempotencyKey(userOne.getId(), key)
                .isEmpty());
    }

    @Test
    void shouldRejectRetrievingUnrelatedTransfer() {

        // ARRANGE: User One creates a transfer to User Two.
        TransferRequest request = new TransferRequest(
                accountOne.getId(),
                accountTwo.getId(),
                new BigDecimal("200.00")
        );

        Transfer transfer = transferService.transfer(
                UUID.randomUUID().toString(),
                request
        );

        // Switch authentication to an unrelated user.
        TestSecurityContext.authenticate(userThree.getEmail());

        // ACT & ASSERT: Unrelated users cannot retrieve the transfer.
        assertThrows(
                TransferNotFoundException.class,
                () -> transferService.getTransferById(transfer.id())
        );
    }

    @Test
    void shouldReturnOnlyParticipatingTransfers() {

        // ARRANGE: Create an outgoing transfer for User One.
        Transfer outgoing = transferService.transfer(
                UUID.randomUUID().toString(),
                new TransferRequest(
                        accountOne.getId(),
                        accountTwo.getId(),
                        new BigDecimal("100.00"))
        );

        TestSecurityContext.authenticate(userTwo.getEmail());

        // Create an incoming transfer for User One.
        Transfer incoming = transferService.transfer(
                UUID.randomUUID().toString(),
                new TransferRequest(
                        accountTwo.getId(),
                        accountOne.getId(),
                        new BigDecimal("50.00"))
        );

        // Create a transfer unrelated to User One.
        transferService.transfer(
                UUID.randomUUID().toString(),
                new TransferRequest(
                        accountTwo.getId(),
                        accountThree.getId(),
                        new BigDecimal("100.00"))
        );

        TestSecurityContext.authenticate(userOne.getEmail());

        // ACT
        List<Transfer> transfers = transferService.getAllTransfers();

        // ASSERT: Only incoming and outgoing transfers are returned.
        assertEquals(2, transfers.size());

        assertTrue(transfers.stream()
                .anyMatch(t -> t.id().equals(outgoing.id())));

        assertTrue(transfers.stream()
                .anyMatch(t -> t.id().equals(incoming.id())));
    }

    @Test // Verify user-scoped idempotency
    void shouldAllowDifferentUsersToReuseSameIdempotencyKey() {

        // ARRANGE
        String key = UUID.randomUUID().toString();
        long transfersBefore = transferRepository.count();

        // ACT: User One submits a transfer.
        Transfer first = transferService.transfer(
                key,
                new TransferRequest(
                        accountOne.getId(),
                        accountTwo.getId(),
                        new BigDecimal("100.00"))
        );

        TestSecurityContext.authenticate(userTwo.getEmail());

        // ACT: User Two submits a different transfer using the same key.
        Transfer second = transferService.transfer(
                key,
                new TransferRequest(
                        accountTwo.getId(),
                        accountThree.getId(),
                        new BigDecimal("200.00"))
        );

        // ASSERT: Both transfers were executed independently.
        assertNotEquals(first.id(), second.id());
        assertEquals(transfersBefore + 2, transferRepository.count());

        // ASSERT: Each user's reservation references their own transfer.
        var firstRecord = idempotencyRepository
                .findByUserIdAndIdempotencyKey(userOne.getId(), key)
                .orElseThrow();

        var secondRecord = idempotencyRepository
                .findByUserIdAndIdempotencyKey(userTwo.getId(), key)
                .orElseThrow();

        assertEquals(first.id(), firstRecord.getTransferId());
        assertEquals(second.id(), secondRecord.getTransferId());
    }

    private UserEntity createTestUser(String fullName) {
        return userRepository.save(
                new UserEntity(
                        fullName,
                        UUID.randomUUID() + "@example.com",
                        "test-password-hash")
        );
    }

    private AccountEntity createTestAccount(
            String ownerName, UserEntity user) {

        return accountRepository.save(
                new AccountEntity(
                        ownerName,
                        new BigDecimal("500.00"),
                        user)
        );
    }
}
