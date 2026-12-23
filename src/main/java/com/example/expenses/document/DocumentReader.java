package com.example.expenses.document;

import com.example.expenses.PipelineProperties;
import com.example.expenses.gemini.GeminiClient;
import com.example.expenses.gemini.GeminiException;
import com.example.expenses.gemini.GeminiProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks the AI for the facts in one document. Answers are saved on disk, so a run that was
 * interrupted continues where it stopped and does not use up the daily limit again.
 */
@Component
public class DocumentReader {

    private final GeminiClient gemini;
    private final String model;
    private final Path cacheDir;
    private final JsonMapper json;
    private final String instructions;
    private final JsonNode answerSchema;

    public DocumentReader(GeminiClient gemini, GeminiProperties geminiProperties,
                          PipelineProperties pipelineProperties, JsonMapper json) throws IOException {
        this.gemini = gemini;
        this.model = geminiProperties.model();
        this.cacheDir = pipelineProperties.cacheDir();
        this.json = json;
        this.instructions = resource("prompts/instructions.md");
        this.answerSchema = json.readTree(resource("prompts/answer-schema.json"));
    }

    /** The claimed amount is not passed in on purpose, so the AI cannot be led by it. */
    public DocumentFacts read(byte[] pdf, String claimDescription) throws IOException {
        String prompt = "Description written by the employee: " + json.writeValueAsString(claimDescription);
        Path cached = cacheDir.resolve(cacheKey(pdf, prompt) + ".json");
        if (Files.exists(cached)) {
            return toFacts(json.readTree(Files.readString(cached)));
        }

        JsonNode answer = gemini.generateJson(instructions, prompt, pdf, answerSchema);
        DocumentFacts facts = toFacts(answer);
        Files.createDirectories(cacheDir);
        Files.writeString(cached, json.writerWithDefaultPrettyPrinter().writeValueAsString(answer));
        return facts;
    }

    private DocumentFacts toFacts(JsonNode answer) {
        try {
            return json.treeToValue(answer, DocumentFacts.class);
        } catch (JacksonException e) {
            throw new GeminiException("The AI answer does not have the expected form", e);
        }
    }

    /** Changes with the model, the prompt, the schema and the document, so old answers are never reused. */
    private String cacheKey(byte[] pdf, String prompt) {
        String question = String.join("\n",
                model, instructions, answerSchema.toString(), prompt, DigestUtils.md5DigestAsHex(pdf));
        return DigestUtils.md5DigestAsHex(question.getBytes(StandardCharsets.UTF_8));
    }

    private static String resource(String path) throws IOException {
        return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    }
}
