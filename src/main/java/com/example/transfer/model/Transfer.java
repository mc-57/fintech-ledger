package com.example.transfer.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Transfer(
        Long id,
        Long fromAccountId,
        Long toAccountId,
        BigDecimal amount,
        Instant createdAt
) {}
