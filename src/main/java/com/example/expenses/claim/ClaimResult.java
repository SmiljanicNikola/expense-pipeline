package com.example.expenses.claim;

import com.example.expenses.document.Category;
import com.example.expenses.policy.Verdict;
import java.math.BigDecimal;

/**
 * One row of results.csv.
 *
 * @param amountEur null when no amount in EUR could be read from the document
 */
public record ClaimResult(String id, Category category, BigDecimal amountEur, Verdict verdict) {
}
