package com.example.expenses.gemini;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param requestsPerMinute kept below the provider's limit, so normal runs never hit it
 * @param maxAttempts       how many times one request is tried before giving up
 * @param firstBackoff      wait after the first temporary error; it doubles after each further one
 * @param maxBackoff        upper bound for a single wait
 */
@Validated
@ConfigurationProperties("gemini")
public record GeminiProperties(
        @NotBlank(message = "Set GEMINI_API_KEY in the environment or in the .env file") String apiKey,
        @NotBlank String baseUrl,
        @NotBlank String model,
        @Min(1) int requestsPerMinute,
        @Min(1) int maxAttempts,
        @NotNull Duration firstBackoff,
        @NotNull Duration maxBackoff) {
}
