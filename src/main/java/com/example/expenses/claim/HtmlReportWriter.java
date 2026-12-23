package com.example.expenses.claim;

import com.example.expenses.policy.Decision;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/** Writes the results as one HTML page that opens in a browser without a server. */
@Component
public class HtmlReportWriter {

    private final ITemplateEngine templates;

    public HtmlReportWriter(ITemplateEngine templates) {
        this.templates = templates;
    }

    public void write(Path file, Path documentsDir, List<ClaimResult> results) throws IOException {
        Context context = new Context(Locale.ENGLISH);
        context.setVariable("results", results);
        context.setVariable("summaries", Arrays.stream(Decision.values())
                .map(decision -> Summary.of(decision, results))
                .toList());
        context.setVariable("documentsPath", relativePath(file, documentsDir));
        Files.writeString(file, templates.process("report", context));
    }

    /** Relative links keep working when the project folder is moved or downloaded. */
    private static String relativePath(Path file, Path documentsDir) {
        Path folder = file.toAbsolutePath().getParent();
        return folder.relativize(documentsDir.toAbsolutePath()).toString().replace(File.separatorChar, '/');
    }

    /** The number of claims with one decision and the sum of their document amounts. */
    record Summary(Decision decision, int count, BigDecimal totalEur) {

        static Summary of(Decision decision, List<ClaimResult> results) {
            List<ClaimResult> matching = results.stream()
                    .filter(result -> result.verdict().decision() == decision)
                    .toList();
            BigDecimal total = matching.stream()
                    .map(ClaimResult::amountEur)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Summary(decision, matching.size(), total);
        }
    }
}
