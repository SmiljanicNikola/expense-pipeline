package com.example.expenses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.expenses.claim.ClaimCsvReader;
import com.example.expenses.claim.HtmlReportWriter;
import com.example.expenses.claim.ResultCsvWriter;
import com.example.expenses.document.Category;
import com.example.expenses.document.DocumentFacts;
import com.example.expenses.document.DocumentFacts.DocumentType;
import com.example.expenses.document.DocumentFacts.Purpose;
import com.example.expenses.document.DocumentReader;
import com.example.expenses.document.LineItem;
import com.example.expenses.document.LineItem.Restriction;
import com.example.expenses.document.LineItem.TransportType;
import com.example.expenses.gemini.GeminiException;
import com.example.expenses.policy.ExpensePolicy;
import com.example.expenses.policy.PolicyEngine;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExpensePipelineTest {

    @TempDir
    private Path folder;

    private final DocumentReader documentReader = mock(DocumentReader.class);
    private Path resultsFile;
    private ExpensePipeline pipeline;

    @BeforeEach
    void setUp() {
        resultsFile = folder.resolve("results.csv");
        ExpensePolicy policy = new ExpensePolicy(
                new BigDecimal("30"), new BigDecimal("80"), new BigDecimal("120"), new BigDecimal("200"));
        pipeline = new ExpensePipeline(
                new PipelineProperties(folder.resolve("claims.csv"), folder, resultsFile,
                        folder.resolve("report.html"), folder),
                new ClaimCsvReader(), documentReader, new PolicyEngine(policy), new ResultCsvWriter(),
                mock(HtmlReportWriter.class));
    }

    @Test
    void continuesWhenADocumentIsMissingOrTheAiFails() throws IOException {
        claims("1,Ana,2026-12-01,10.00,Missing,missing.pdf",
                "2,Ana,2026-12-01,10.00,Failing,a.pdf",
                "3,Ana,2026-12-01,10.00,Lunch,b.pdf");
        when(documentReader.read(any(), eq("Failing"))).thenThrow(new GeminiException("no answer"));
        when(documentReader.read(any(), eq("Lunch"))).thenReturn(lunch());

        pipeline.run();

        assertThat(resultsFile).content()
                .contains("1,other,,MANUAL_REVIEW,", "the file missing.pdf is missing")
                .contains("2,other,,MANUAL_REVIEW,", "no answer")
                .contains("3,meal,10.00,APPROVED,");
    }

    @Test
    void findsANewScanOfTheSameDocument() throws IOException {
        claims("1,Ana,2026-12-01,10.00,Lunch,a.pdf", "2,Ivan,2026-12-02,10.00,Lunch,b.pdf");
        when(documentReader.read(any(), eq("Lunch"))).thenReturn(lunch());

        pipeline.run();

        assertThat(resultsFile).content()
                .contains("1,meal,10.00,MANUAL_REVIEW,", "attached to claim 2 (Ivan")
                .contains("2,meal,10.00,MANUAL_REVIEW,", "attached to claim 1 (Ana");
    }

    private void claims(String... rows) throws IOException {
        Files.writeString(folder.resolve("claims.csv"),
                "id,employee,submitted_date,amount_eur,description,document\n" + String.join("\n", rows));
        Files.writeString(folder.resolve("a.pdf"), "first file");
        Files.writeString(folder.resolve("b.pdf"), "second file");
    }

    private static DocumentFacts lunch() {
        BigDecimal price = new BigDecimal("10.00");
        LineItem soup = new LineItem("Soup", price, Category.MEAL, TransportType.NOT_TRANSPORT, Restriction.NONE);
        return new DocumentFacts(DocumentType.RECEIPT, "7/2026", "2026-12-01", "EUR", price, true,
                List.of(soup), 0, false, null, "the receipt shows lunch", Purpose.CLEAR);
    }
}
