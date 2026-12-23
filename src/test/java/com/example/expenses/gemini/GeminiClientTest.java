package com.example.expenses.gemini;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class GeminiClientTest {

    private static final String URL = "https://gemini.test/v1beta/models/test-model:generateContent";
    private static final ResponseCreator GOOD_ANSWER = answer("{\\\"total\\\": 12.5}");

    private final JsonMapper json = new JsonMapper();
    private final FakeTime time = new FakeTime();
    private final RestClient.Builder http = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(http).build();
    private final GeminiClient client = new GeminiClient(
            http,
            new GeminiProperties("secret", "https://gemini.test", "test-model", 60, 3,
                    Duration.ofSeconds(5), Duration.ofSeconds(60)),
            new RateLimiter(60, time, time), time, json);

    @Test
    void returnsTheJsonAnswer() {
        respondWith(GOOD_ANSWER);

        assertThat(call().path("total").asDouble()).isEqualTo(12.5);
        server.verify();
    }

    @Test
    void waitsAsLongAsTheServiceAsksAfterARateLimitError() {
        respondWith(
                error(HttpStatus.TOO_MANY_REQUESTS, """
                        {"error": {"details": [{"@type": "RetryInfo", "retryDelay": "33.2s"}]}}"""),
                GOOD_ANSWER);

        assertThat(call().path("total").asDouble()).isEqualTo(12.5);
        assertThat(time.sleeps).contains(Duration.ofSeconds(34));
        server.verify();
    }

    @Test
    void recoversFromBusyServiceAndBrokenAnswer() {
        respondWith(error(HttpStatus.SERVICE_UNAVAILABLE, "busy"), answer("{not json"), GOOD_ANSWER);

        assertThat(call().path("total").asDouble()).isEqualTo(12.5);
        assertThat(time.sleeps).contains(Duration.ofSeconds(5), Duration.ofSeconds(10));
        server.verify();
    }

    @Test
    void recoversWhenTheConnectionBreaksDuringTheAnswer() {
        respondWith(withSuccess("{\"candidates\": [", MediaType.APPLICATION_JSON), GOOD_ANSWER);

        assertThat(call().path("total").asDouble()).isEqualTo(12.5);
        server.verify();
    }

    @Test
    void givesUpOnTheDocumentAfterTheLastAttempt() {
        respondWith(
                withException(new IOException("timeout")),
                withException(new IOException("timeout")),
                withException(new IOException("timeout")));

        assertThatThrownBy(this::call).isInstanceOf(GeminiException.class).hasMessageContaining("3 attempts");
        server.verify();
    }

    @Test
    void doesNotRetryWhenTheDailyLimitIsUsedUp() {
        respondWith(error(HttpStatus.TOO_MANY_REQUESTS, """
                {"error": {"details": [{"violations": [{"quotaId": "RequestsPerDayPerProject"}]}]}}"""));

        assertThatThrownBy(this::call).isInstanceOf(GeminiException.class).hasMessageContaining("daily");
        server.verify();
    }

    @Test
    void stopsTheRunWhenTheKeyIsWrong() {
        respondWith(error(HttpStatus.BAD_REQUEST, """
                {"error": {"details": [{"reason": "API_KEY_INVALID"}]}}"""));

        assertThatThrownBy(this::call).isInstanceOf(GeminiSetupException.class);
        server.verify();
    }

    private JsonNode call() {
        return client.generateJson("instructions", "prompt", new byte[] {1, 2, 3}, json.createObjectNode());
    }

    private void respondWith(ResponseCreator... responses) {
        for (ResponseCreator response : responses) {
            server.expect(requestTo(URL)).andExpect(header("x-goog-api-key", "secret")).andRespond(response);
        }
    }

    private static ResponseCreator answer(String escapedJson) {
        return withSuccess("""
                {"candidates": [{"content": {"parts": [{"text": "%s"}]}}]}""".formatted(escapedJson),
                MediaType.APPLICATION_JSON);
    }

    private static ResponseCreator error(HttpStatus status, String body) {
        return withStatus(status).body(body).contentType(MediaType.APPLICATION_JSON);
    }
}
