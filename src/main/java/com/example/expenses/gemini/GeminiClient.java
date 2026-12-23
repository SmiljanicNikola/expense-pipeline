package com.example.expenses.gemini;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends one PDF with a prompt to Gemini and returns the JSON answer.
 * Every attempt, including retries, goes through the rate limiter.
 */
public class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);
    private static final Set<Integer> TEMPORARY_STATUSES = Set.of(408, 429, 500, 502, 503, 504);
    private static final Set<Integer> SETUP_STATUSES = Set.of(401, 403, 404);

    private final RestClient http;
    private final GeminiProperties properties;
    private final RateLimiter rateLimiter;
    private final Sleeper sleeper;
    private final JsonMapper json;

    public GeminiClient(RestClient.Builder http, GeminiProperties properties, RateLimiter rateLimiter,
                        Sleeper sleeper, JsonMapper json) {
        this.http = http
                .baseUrl(properties.baseUrl())
                .defaultHeader("x-goog-api-key", properties.apiKey())
                .build();
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.sleeper = sleeper;
        this.json = json;
    }

    /**
     * @throws GeminiException      this document failed, others may still work
     * @throws GeminiSetupException no request can work until the setup is fixed
     */
    public JsonNode generateJson(String instructions, String prompt, byte[] pdf, JsonNode answerSchema) {
        Map<String, Object> request = requestBody(instructions, prompt, pdf, answerSchema);
        Duration backoff = properties.firstBackoff();

        for (int attempt = 1; ; attempt++) {
            rateLimiter.acquire();
            try {
                return parseAnswer(send(request));
            } catch (TemporaryFailure failure) {
                if (attempt >= properties.maxAttempts()) {
                    throw new GeminiException("The AI service gave no usable answer after " + attempt
                            + " attempts (" + failure.getMessage() + ")", failure);
                }
                Duration wait = longer(backoff, failure.retryAfter);
                log.warn("Attempt {} of {} failed: {}. Trying again in {} s.",
                        attempt, properties.maxAttempts(), failure.getMessage(), wait.toSeconds());
                sleeper.sleep(wait);
                backoff = shorter(backoff.multipliedBy(2), properties.maxBackoff());
            }
        }
    }

    private static Map<String, Object> requestBody(String instructions, String prompt, byte[] pdf,
                                                   JsonNode answerSchema) {
        return Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", instructions))),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(
                                Map.of("inlineData", Map.of(
                                        "mimeType", MediaType.APPLICATION_PDF_VALUE,
                                        "data", Base64.getEncoder().encodeToString(pdf))),
                                Map.of("text", prompt)))),
                "generationConfig", Map.of(
                        "temperature", 0,
                        "responseMimeType", MediaType.APPLICATION_JSON_VALUE,
                        "responseJsonSchema", answerSchema));
    }

    private JsonNode send(Map<String, Object> request) {
        try {
            return http.post()
                    .uri("/v1beta/models/{model}:generateContent", properties.model())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw classify(e);
        } catch (RestClientException e) {
            throw new TemporaryFailure("no connection, timeout or unreadable response", Duration.ZERO);
        }
    }

    private RuntimeException classify(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        String body = e.getResponseBodyAsString();

        if (status == 429 && body.contains("PerDay")) {
            return new GeminiException("The daily request limit of the AI service is used up");
        }
        if (TEMPORARY_STATUSES.contains(status)) {
            return new TemporaryFailure("HTTP " + status, retryDelay(body));
        }
        if (SETUP_STATUSES.contains(status) || body.contains("API_KEY_INVALID")) {
            return new GeminiSetupException("Gemini refused the request (HTTP " + status
                    + "). Check GEMINI_API_KEY and the model name '" + properties.model() + "'.");
        }
        return new GeminiException("The AI service could not process this document (HTTP " + status + ")", e);
    }

    /** Gemini says how long to wait in error.details[].retryDelay, for example "34s". */
    private Duration retryDelay(String errorBody) {
        try {
            for (JsonNode detail : json.readTree(errorBody).path("error").path("details")) {
                String delay = detail.path("retryDelay").asString("");
                if (delay.matches("\\d+(\\.\\d+)?s")) {
                    double seconds = Double.parseDouble(delay.substring(0, delay.length() - 1));
                    return Duration.ofSeconds((long) Math.ceil(seconds));
                }
            }
        } catch (JacksonException e) {
            log.debug("Error response is not JSON", e);
        }
        return Duration.ZERO;
    }

    private JsonNode parseAnswer(JsonNode response) {
        JsonNode candidate = response == null ? json.missingNode() : response.path("candidates").path(0);
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asString(""));
            }
        }
        if (text.isEmpty()) {
            throw new TemporaryFailure("empty answer", Duration.ZERO);
        }
        try {
            return json.readTree(text.toString());
        } catch (JacksonException e) {
            throw new TemporaryFailure("answer is not valid JSON", Duration.ZERO);
        }
    }

    private static Duration longer(Duration a, Duration b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    private static Duration shorter(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    /** Worth trying again: rate limit, busy service, network problem or a broken answer. */
    private static final class TemporaryFailure extends RuntimeException {

        private final Duration retryAfter;

        private TemporaryFailure(String message, Duration retryAfter) {
            super(message);
            this.retryAfter = retryAfter;
        }
    }
}
