package com.example.account.service;

import com.example.account.dto.DepositRequest;
import com.example.account.entity.AccountEntity;
import com.example.account.exception.AccountNotFoundException;
import com.example.account.model.Account;
import com.example.account.repository.AccountRepository;
import com.example.support.TestSecurityContext;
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
class AccountAuthorizationIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16");

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    private UserEntity userOne;
    private UserEntity userTwo;

    private AccountEntity accountOne;
    private AccountEntity accountTwo;

    @BeforeEach
    void setUp() {
        userOne = createTestUser("Test User One");
        userTwo = createTestUser("Test User Two");

        accountOne = accountRepository.save(
                new AccountEntity(
                        "Account One",
                        new BigDecimal("500.00"),
                        userOne)
        );

        accountTwo = accountRepository.save(
                new AccountEntity(
                        "Account Two",
                        new BigDecimal("500.00"),
                        userTwo)
        );

        TestSecurityContext.authenticate(userOne.getEmail());
    }

    @AfterEach
    void tearDown() {
        TestSecurityContext.clear();
    }

    @Test // Unauthorized account retrieval
    void shouldRejectRetrievingAnotherUsersAccount() {

        // ACT & ASSERT: Another user's account must not be accessible.
        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.getAccountById(accountTwo.getId())
        );
    }

    @Test // Rejects unauthorized deposits
    void shouldRejectDepositingIntoAnotherUsersAccount() {

        // ARRANGE
        DepositRequest request = new DepositRequest(
                new BigDecimal("200.00")
        );

        // ACT & ASSERT: Reject unauthorized deposit.
        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.deposit(accountTwo.getId(), request)
        );

        // ASSERT: Verify the persisted balance remains unchanged.
        BigDecimal balance = accountRepository
                .findById(accountTwo.getId())
                .orElseThrow()
                .getBalance();

        assertEquals(0, balance.compareTo(new BigDecimal("500.00")));
    }

    @Test
    void shouldReturnOnlyOwnedAccounts() {

        // ACT
        List<Account> accounts = accountService.getAllAccounts();

        // ASSERT: Only the authenticated user's account is returned.
        assertEquals(1, accounts.size());
        assertEquals(accountOne.getId(), accounts.get(0).id());
    }

    private UserEntity createTestUser(String fullName) {
        return userRepository.save(
                new UserEntity(
                        fullName,
                        UUID.randomUUID() + "@example.com",
                        "test-password-hash")
        );
    }
}
