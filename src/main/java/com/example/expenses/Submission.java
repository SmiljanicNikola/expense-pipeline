package com.example.expenses;

import com.example.expenses.claim.Claim;
import com.example.expenses.document.DocumentFacts;

/**
 * A claim together with what was read from its document.
 *
 * @param fileHash null when the file is missing
 * @param facts    null when the document could not be read
 * @param problem  why the document could not be read, otherwise null
 */
record Submission(Claim claim, String fileHash, DocumentFacts facts, String problem) {

    /** True for the same file, and also for a new scan or copy of the same document. */
    boolean hasSameDocumentAs(Submission other) {
        boolean sameFile = fileHash != null && fileHash.equals(other.fileHash);
        return sameFile || facts != null && other.facts != null && facts.isSameDocumentAs(other.facts);
    }
}
