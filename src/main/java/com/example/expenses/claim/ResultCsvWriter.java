package com.example.expenses.claim;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.springframework.stereotype.Component;

@Component
public class ResultCsvWriter {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader("id", "category", "amount_eur", "decision", "reasoning")
            .setRecordSeparator('\n')
            .get();

    public void write(Path file, List<ClaimResult> results) throws IOException {
        try (Writer writer = Files.newBufferedWriter(file); var csv = FORMAT.print(writer)) {
            for (ClaimResult result : results) {
                csv.printRecord(
                        result.claim().id(),
                        result.category().label(),
                        twoDecimals(result.amountEur()),
                        result.verdict().decision(),
                        result.verdict().reasoning());
            }
        }
    }

    private static String twoDecimals(BigDecimal amount) {
        return amount == null ? "" : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
