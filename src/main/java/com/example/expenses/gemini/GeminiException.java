package com.example.expenses.gemini;

/** One document could not be processed by the AI. The rest of the run can go on. */
public class GeminiException extends RuntimeException {

    public GeminiException(String message) {
        super(message);
    }

    public GeminiException(String message, Throwable cause) {
        super(message, cause);
    }
}
