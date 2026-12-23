package com.example.expenses.gemini;

/** Wrong key, unknown model or similar: every request would fail, so the run must stop. */
public class GeminiSetupException extends RuntimeException {

    public GeminiSetupException(String message) {
        super(message);
    }
}
