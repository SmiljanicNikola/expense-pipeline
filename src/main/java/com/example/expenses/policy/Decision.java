package com.example.expenses.policy;

/** Ordered by strength: when several rules apply, the last one here wins. */
public enum Decision {
    APPROVED, MANUAL_REVIEW, REJECTED
}
