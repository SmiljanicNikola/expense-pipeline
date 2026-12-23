package com.example.expenses.gemini;

import java.time.Duration;

/** Waiting, behind an interface so tests do not really wait. */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration);

    static Sleeper real() {
        return duration -> {
            try {
                Thread.sleep(duration);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for the AI service", e);
            }
        };
    }
}
