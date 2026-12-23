package com.example.expenses.gemini;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class GeminiConfiguration {

    @Bean
    GeminiClient geminiClient(RestClient.Builder http, GeminiProperties properties, JsonMapper json) {
        Sleeper sleeper = Sleeper.real();
        RateLimiter rateLimiter = new RateLimiter(properties.requestsPerMinute(), Clock.systemUTC(), sleeper);
        return new GeminiClient(http, properties, rateLimiter, sleeper, json);
    }
}
