package com.example.expenses.gemini;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Spaces requests evenly, so no one-minute window can hold more than the allowed number. */
public class RateLimiter {

    private final Duration interval;
    private final Clock clock;
    private final Sleeper sleeper;
    private Instant nextSlot = Instant.MIN;

    public RateLimiter(int requestsPerMinute, Clock clock, Sleeper sleeper) {
        this.interval = Duration.ofMinutes(1).dividedBy(requestsPerMinute);
        this.clock = clock;
        this.sleeper = sleeper;
    }

    public synchronized void acquire() {
        Instant now = clock.instant();
        if (now.isBefore(nextSlot)) {
            sleeper.sleep(Duration.between(now, nextSlot));
            now = nextSlot;
        }
        nextSlot = now.plus(interval);
    }
}
