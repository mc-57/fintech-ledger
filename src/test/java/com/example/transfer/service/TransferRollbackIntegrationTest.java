package com.example.transfer.service;

import com.example.account.entity.AccountEntity;
import com.example.account.repository.AccountRepository;
import com.example.support.TestSecurityContext;
import com.example.transfer.dto.TransferRequest;
import com.example.transfer.entity.TransferEntity;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class TransferRollbackIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres
            = new PostgreSQLContainer("postgres:16");

    @Autowired
    private TransferService transferService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TransferIdempotencyRepository idempotencyRepository;

    @MockitoBean
    private TransferRepository transferRepository;

    private UserEntity userOne;
    private UserEntity userTwo;

    @BeforeEach
    void setUp() {
        userOne = createTestUser("Test User One");
        userTwo = createTestUser("Test User Two");

        TestSecurityContext.authenticate(userOne.getEmail());
    }

    @AfterEach
    void tearDown() {
        TestSecurityContext.clear();
    }

    @Test
    void shouldRollbackBalancesWhenTransferRecordingFails() {

        // ARRANGE: Create two real accounts in PostgreSQL.
        AccountEntity sender = accountRepository.save(
                new AccountEntity(
                        "Sender",
                        new BigDecimal("500.00"),
                        userOne)
        );

        AccountEntity recipient = accountRepository.save(
                new AccountEntity(
                        "Recipient",
                        new BigDecimal("100.00"),
                        userTwo)
        );

        String key = UUID.randomUUID().toString();

        TransferRequest request = new TransferRequest(
                sender.getId(),
                recipient.getId(),
                new BigDecimal("200.00")
        );

        // Simulate a database failure when the transfer record is saved.
        // AccountRepository remains real; only TransferRepository is mocked.
        when(transferRepository.save(any(TransferEntity.class)))
                .thenThrow(new RuntimeException("Simulated transfer recording failure"));

        // ACT & ASSERT: Execute transfer and verify the intended failure triggered the rollback.
        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> transferService.transfer(key, request)
        );

        assertEquals(
                "Simulated transfer recording failure",
                exception.getMessage()
        );

        verify(transferRepository).save(any(TransferEntity.class));

        // ASSERT: Read database after the failed transaction.
        BigDecimal senderBalance = accountRepository.findById(sender.getId())
                .orElseThrow()
                .getBalance();

        BigDecimal recipientBalance = accountRepository.findById(recipient.getId())
                .orElseThrow()
                .getBalance();

        // ASSERT: Verify neither account should retain the attempted RM200 transfer.
        assertEquals(0, senderBalance.compareTo(new BigDecimal("500.00")));
        assertEquals(0, recipientBalance.compareTo(new BigDecimal("100.00")));

        // ASSERT: Verify no committed idempotency reservation.
        assertTrue(idempotencyRepository
                .findByUserIdAndIdempotencyKey(userOne.getId(), key)
                .isEmpty());
    }

    private UserEntity createTestUser(String fullName) {
        return userRepository.save(
                new UserEntity(
                        fullName,
                        UUID.randomUUID() + "@example.com",
                        "test-password-hash"
                )
        );
    }
}
