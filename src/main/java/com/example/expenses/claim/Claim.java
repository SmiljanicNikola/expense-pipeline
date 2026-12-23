package com.example.expenses.claim;

import java.math.BigDecimal;

/** One row of claims.csv. */
public record Claim(
        String id,
        String employee,
        String submittedDate,
        BigDecimal amountEur,
        String description,
        String document) {
}
