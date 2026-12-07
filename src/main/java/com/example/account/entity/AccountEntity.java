package com.example.account.entity;

import com.example.user.entity.UserEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "accounts")
public class AccountEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_name", nullable = false)
    private String ownerName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    /**
     * Registered user who owns this account.
     * (by default is EAGER) for ManyToOne
     * Use LAZY fetching to avoid loading the associated
     * user's details unnecessarily when retrieving accounts.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    protected AccountEntity() {
        // No-argument constructor required by JPA
    }

    public AccountEntity(String ownerName, BigDecimal balance, UserEntity user) {
        this.ownerName = ownerName;
        this.balance = balance;
        this.user = user;
    }

    public Long getId() {
        return id;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public UserEntity getUser() {
        return user;
    }

    public void updateBalance(BigDecimal newBalance) {
        this.balance = newBalance;
    }

}
