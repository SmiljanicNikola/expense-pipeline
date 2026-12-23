package com.example.expenses;

import com.example.expenses.claim.Claim;
import com.example.expenses.claim.ClaimCsvReader;
import com.example.expenses.claim.ClaimResult;
import com.example.expenses.claim.HtmlReportWriter;
import com.example.expenses.claim.ResultCsvWriter;
import com.example.expenses.document.Category;
import com.example.expenses.document.DocumentFacts;
import com.example.expenses.document.DocumentReader;
import com.example.expenses.gemini.GeminiException;
import com.example.expenses.policy.PolicyEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

/**
 * Reads all documents first and decides afterwards, because duplicates can only be found
 * when every document is known.
 */
@Component
public class ExpensePipeline implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ExpensePipeline.class);

    private final PipelineProperties properties;
    private final ClaimCsvReader claimReader;
    private final DocumentReader documentReader;
    private final PolicyEngine policyEngine;
    private final ResultCsvWriter resultWriter;
    private final HtmlReportWriter reportWriter;

    public ExpensePipeline(PipelineProperties properties, ClaimCsvReader claimReader, DocumentReader documentReader,
                           PolicyEngine policyEngine, ResultCsvWriter resultWriter, HtmlReportWriter reportWriter) {
        this.properties = properties;
        this.claimReader = claimReader;
        this.documentReader = documentReader;
        this.policyEngine = policyEngine;
        this.resultWriter = resultWriter;
        this.reportWriter = reportWriter;
    }

    @Override
    public void run(String... args) throws IOException {
        List<Claim> claims = claimReader.read(properties.claimsFile());
        List<Submission> submissions = new ArrayList<>();
        for (Claim claim : claims) {
            log.info("Reading document {} of {}: {}", submissions.size() + 1, claims.size(), claim.document());
            submissions.add(readDocument(claim));
        }

        List<ClaimResult> results = submissions.stream()
                .map(submission -> decide(submission, submissions))
                .toList();
        resultWriter.write(properties.resultsFile(), results);
        reportWriter.write(properties.reportFile(), properties.documentsDir(), results);
        results.forEach(result -> log.info("Claim {}: {}. {}",
                result.claim().id(), result.verdict().decision(), result.verdict().reasoning()));
        log.info("Saved {} results to {} and {}", results.size(), properties.resultsFile(), properties.reportFile());
    }

    /** A problem with one document must not stop the others, so it is recorded and not thrown. */
    private Submission readDocument(Claim claim) throws IOException {
        Path file = properties.documentsDir().resolve(claim.document());
        if (!Files.isRegularFile(file)) {
            return new Submission(claim, null, null, "the file " + claim.document() + " is missing");
        }
        byte[] pdf = Files.readAllBytes(file);
        String fileHash = DigestUtils.md5DigestAsHex(pdf);
        try {
            return new Submission(claim, fileHash, documentReader.read(pdf, claim.description()), null);
        } catch (GeminiException e) {
            log.warn("Claim {} goes to manual review: {}", claim.id(), e.getMessage());
            return new Submission(claim, fileHash, null, e.getMessage());
        }
    }

    private ClaimResult decide(Submission submission, List<Submission> all) {
        Claim claim = submission.claim();
        List<Claim> sameDocument = all.stream()
                .filter(other -> other != submission && other.hasSameDocumentAs(submission))
                .map(Submission::claim)
                .toList();

        DocumentFacts facts = submission.facts();
        if (facts == null) {
            return new ClaimResult(claim, Category.OTHER, null,
                    policyEngine.undecidable(submission.problem(), sameDocument));
        }
        return new ClaimResult(claim, facts.mainCategory(), facts.isInEuro() ? facts.total() : null,
                policyEngine.decide(claim, facts, sameDocument));
    }
}
