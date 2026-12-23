package com.example.expenses;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.junit.jupiter.api.Test;

/** Compares results.csv from the last run with answers prepared from the documents before the first run. */
class ExpectedResultsTest {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();

    @Test
    void lastRunGivesTheExpectedAnswers() throws IOException {
        assertThat(answers(Path.of("results.csv")))
                .containsExactlyElementsOf(answers(Path.of("src/test/resources/expected-results.csv")));
    }

    private static List<String> answers(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file); var rows = FORMAT.parse(reader)) {
            return rows.stream()
                    .map(row -> String.join(" ",
                            row.get("id"), row.get("category"), row.get("amount_eur"), row.get("decision")))
                    .toList();
        }
    }
}
