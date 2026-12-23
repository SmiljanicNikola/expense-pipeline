package com.example.expenses.claim;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.expenses.document.Category;
import com.example.expenses.policy.Decision;
import com.example.expenses.policy.Verdict;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class HtmlReportWriterTest {

    @TempDir
    private Path folder;

    private String page;

    @BeforeEach
    void writeReport() throws IOException {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        SpringTemplateEngine templates = new SpringTemplateEngine();
        templates.setTemplateResolver(resolver);

        Path file = folder.resolve("report.html");
        new HtmlReportWriter(templates).write(file, folder.resolve("data/documents"), List.of(
                result("1", "Lunch <script>alert(1)</script>", new BigDecimal("1250.5"), Decision.REJECTED),
                result("2", "Unreadable", null, Decision.MANUAL_REVIEW)));
        page = Files.readString(file);
    }

    @Test
    void showsAmountsAndLinksToTheDocuments() {
        assertThat(page)
                .contains("1,250.50 EUR", "differs from claim", "not available", "Showing 2 of 2 claims")
                .contains("href=\"data/documents/document_1.pdf\"");
    }

    @Test
    void textFromClaimsCannotAddCodeToThePage() {
        assertThat(page).contains("Lunch &lt;script&gt;").doesNotContain("<script>alert");
    }

    private static ClaimResult result(String id, String description, BigDecimal amount, Decision decision) {
        Claim claim = new Claim(id, "Ana", "2026-12-01", BigDecimal.TEN, description, "document_" + id + ".pdf");
        return new ClaimResult(claim, Category.MEAL, amount, new Verdict(decision, "Because."));
    }
}
