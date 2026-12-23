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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvTest {

    @TempDir
    private Path folder;

    @Test
    void readsClaimsWithQuotesAndSerbianLetters() throws IOException {
        Path file = Files.writeString(folder.resolve("claims.csv"), """
                id,employee,submitted_date,amount_eur,description,document
                1,Đorđe,2026-12-04,22.00,"Lunch with client, Beta Ltd",document_761.pdf
                """);

        assertThat(new ClaimCsvReader().read(file)).containsExactly(new Claim(
                "1", "Đorđe", "2026-12-04", new BigDecimal("22.00"), "Lunch with client, Beta Ltd", "document_761.pdf"));
    }

    @Test
    void writesResultsInTheRequiredFormat() throws IOException {
        Path file = folder.resolve("results.csv");

        new ResultCsvWriter().write(file, List.of(
                new ClaimResult(claim("1"), Category.MEAL, new BigDecimal("24.8"),
                        new Verdict(Decision.APPROVED, "Meal, within the limit.")),
                new ClaimResult(claim("2"), Category.OTHER, null,
                        new Verdict(Decision.MANUAL_REVIEW, "Not readable."))));

        assertThat(file).hasContent("""
                id,category,amount_eur,decision,reasoning
                1,meal,24.80,APPROVED,"Meal, within the limit."
                2,other,,MANUAL_REVIEW,Not readable.
                """);
    }

    private static Claim claim(String id) {
        return new Claim(id, "Ana", "2026-12-04", new BigDecimal("24.80"), "Lunch", "document.pdf");
    }
}
