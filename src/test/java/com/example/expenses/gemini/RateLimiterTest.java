package com.example.expenses.gemini;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private final FakeTime time = new FakeTime();
    private final RateLimiter limiter = new RateLimiter(12, time, time);

    @Test
    void neverStartsMoreRequestsPerMinuteThanAllowed() {
        List<Long> starts = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            limiter.acquire();
            starts.add(time.instant().toEpochMilli());
        }

        for (long start : starts) {
            assertThat(starts.stream().filter(s -> s >= start && s < start + 60_000).count())
                    .isLessThanOrEqualTo(12);
        }
    }

    @Test
    void doesNotWaitWhenTheLastRequestWasLongAgo() {
        limiter.acquire();
        time.sleep(Duration.ofSeconds(30));
        long before = time.instant().toEpochMilli();

        limiter.acquire();

        assertThat(time.instant().toEpochMilli()).isEqualTo(before);
    }
}
