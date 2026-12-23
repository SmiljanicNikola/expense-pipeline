package com.example.expenses.policy;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** The decision for one claim with an explanation of one or two sentences. */
public record Verdict(Decision decision, String reasoning) {

    /** The strongest decision wins and only the findings behind it are explained. */
    static Verdict from(List<Finding> findings) {
        Decision decision = findings.stream().map(Finding::decision).max(Decision::compareTo).orElseThrow();
        List<Finding> decisive = findings.stream().filter(finding -> finding.decision() == decision).toList();

        String reasoning = sentence(decisive.stream().map(Finding::reason).collect(Collectors.joining("; ")));
        String checks = decisive.stream()
                .map(Finding::reviewerCheck)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", and "));
        return new Verdict(decision, checks.isEmpty() ? reasoning : reasoning + " " + sentence("Please " + checks));
    }

    private static String sentence(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1) + ".";
    }
}
