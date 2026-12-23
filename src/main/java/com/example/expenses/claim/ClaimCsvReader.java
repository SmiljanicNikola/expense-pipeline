package com.example.expenses.claim;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

@Component
public class ClaimCsvReader {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setTrim(true)
            .setIgnoreEmptyLines(true)
            .get();

    public List<Claim> read(Path file) throws IOException {
        List<Claim> claims = new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(file); var records = FORMAT.parse(reader)) {
            for (CSVRecord row : records) {
                claims.add(toClaim(row));
            }
        }
        return claims;
    }

    private static Claim toClaim(CSVRecord row) {
        try {
            return new Claim(
                    row.get("id"),
                    row.get("employee"),
                    row.get("submitted_date"),
                    new BigDecimal(row.get("amount_eur")),
                    row.get("description"),
                    row.get("document"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Row " + row.getRecordNumber() + " of the claims file is not valid: " + e.getMessage(), e);
        }
    }
}
