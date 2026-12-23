package com.example.expenses.policy;

/** Ordered by strength: when several rules apply, the last one here wins. */
public enum Decision {
    APPROVED("Approved"), MANUAL_REVIEW("Manual review"), REJECTED("Rejected");

    private final String label;

    Decision(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
