package com.example.expenses.policy;

/**
 * The outcome of one policy rule.
 *
 * @param reason        a clause without a full stop
 * @param reviewerCheck what a person should check, or null when no review is needed
 */
record Finding(Decision decision, String reason, String reviewerCheck) {

    static Finding approved(String reason) {
        return new Finding(Decision.APPROVED, reason, null);
    }

    static Finding rejected(String reason) {
        return new Finding(Decision.REJECTED, reason, null);
    }

    static Finding review(String reason, String reviewerCheck) {
        return new Finding(Decision.MANUAL_REVIEW, reason, reviewerCheck);
    }
}
