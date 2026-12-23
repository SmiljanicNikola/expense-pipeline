package com.example.expenses.policy;

import static com.example.expenses.policy.Finding.approved;
import static com.example.expenses.policy.Finding.rejected;
import static com.example.expenses.policy.Finding.review;

import com.example.expenses.claim.Claim;
import com.example.expenses.document.Category;
import com.example.expenses.document.DocumentFacts;
import com.example.expenses.document.LineItem.Restriction;
import com.example.expenses.document.LineItem.TransportType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Applies the expense policy to the facts the AI has read.
 *
 * <p>REJECTED means the document proves that a rule is broken. MANUAL_REVIEW means the policy asks
 * for it, or that something is missing or contradictory and a person can clear it up.
 */
@Component
public class PolicyEngine {

    private static final Set<Category> PURCHASES =
            Set.of(Category.EQUIPMENT, Category.SOFTWARE, Category.SERVICES);

    private final ExpensePolicy policy;

    public PolicyEngine(ExpensePolicy policy) {
        this.policy = policy;
    }

    /** @param sameDocument other claims that have the same document attached */
    public Verdict decide(Claim claim, DocumentFacts facts, List<Claim> sameDocument) {
        List<Finding> findings = new ArrayList<>();
        checkDuplicates(sameDocument, findings);

        if (facts.isCreditNote()) {
            findings.add(review("this is a credit note for " + eur(facts.total()),
                    "check that the original expense was reimbursed and deduct the refund"));
            return Verdict.from(findings);
        }
        Optional<Finding> readingProblem = findReadingProblem(facts);
        if (readingProblem.isPresent()) {
            findings.add(readingProblem.get());
            return Verdict.from(findings);
        }

        checkAmount(claim, facts, findings);
        checkRestrictedItems(facts, findings);
        checkMeal(facts, findings);
        checkAccommodation(facts, findings);
        checkPurchases(facts, findings);
        checkPurpose(claim, facts, findings);
        return Verdict.from(findings);
    }

    /** The document could not be read at all, so no rule can be applied. */
    public Verdict undecidable(String problem, List<Claim> sameDocument) {
        List<Finding> findings = new ArrayList<>();
        findings.add(review("the document was not processed automatically: " + problem,
                "review the document by hand"));
        checkDuplicates(sameDocument, findings);
        return Verdict.from(findings);
    }

    /** The rules need complete facts in EUR. Without them a claim is neither approved nor rejected. */
    private static Optional<Finding> findReadingProblem(DocumentFacts facts) {
        if (!facts.fullyReadable()) {
            return Optional.of(review("parts of the document cannot be read with certainty",
                    "read the amounts and items in the PDF"));
        }
        if (facts.sumOfLineItems().compareTo(facts.total()) != 0) {
            return Optional.of(review("the line items add up to " + amount(facts.sumOfLineItems())
                    + " but the total is " + amount(facts.total()), "check the amounts in the PDF"));
        }
        if (!facts.isInEuro()) {
            return Optional.of(review("the document is in " + facts.currency() + " and shows no total in EUR",
                    "convert the amount and compare it with the claim"));
        }
        return Optional.empty();
    }

    private static void checkDuplicates(List<Claim> sameDocument, List<Finding> findings) {
        if (!sameDocument.isEmpty()) {
            String others = sameDocument.stream()
                    .map(other -> other.id() + " (" + other.employee() + ", submitted " + other.submittedDate() + ")")
                    .collect(Collectors.joining(" and "));
            findings.add(review("the same document is also attached to claim " + others,
                    "check which claim is valid and pay it only once"));
        }
    }

    private static void checkAmount(Claim claim, DocumentFacts facts, List<Finding> findings) {
        if (claim.amountEur().compareTo(facts.total()) != 0) {
            findings.add(rejected("the claim is for " + eur(claim.amountEur())
                    + " but the document shows " + eur(facts.total())));
        }
    }

    private static void checkRestrictedItems(DocumentFacts facts, List<Finding> findings) {
        List<String> alcohol = facts.itemsWith(Restriction.ALCOHOL);
        if (!alcohol.isEmpty()) {
            findings.add(rejected("alcohol is not reimbursed (" + String.join(", ", alcohol) + ")"));
        }
        List<String> personal = facts.itemsWith(Restriction.PERSONAL);
        if (!personal.isEmpty()) {
            findings.add(rejected("personal expenses are not reimbursed (" + String.join(", ", personal) + ")"));
        }
    }

    private void checkMeal(DocumentFacts facts, List<Finding> findings) {
        BigDecimal cost = facts.sumOf(Set.of(Category.MEAL));
        if (cost.signum() == 0) {
            return;
        }
        boolean withNamedClient = facts.mealWithClient() && facts.namesClient();
        String meal = withNamedClient ? "meal with client " + facts.clientName() : "meal";
        BigDecimal limit = withNamedClient ? policy.clientMealLimit() : policy.mealLimit();

        if (isWithin(cost, limit)) {
            findings.add(approved(within(meal, cost, limit)));
        } else if (facts.mealWithClient() && !withNamedClient && isWithin(cost, policy.clientMealLimit())) {
            findings.add(review("the client's name is missing for a client meal of " + eur(cost),
                    "ask who the client was"));
        } else {
            findings.add(rejected(over(meal, cost, limit)));
        }
    }

    private void checkAccommodation(DocumentFacts facts, List<Finding> findings) {
        BigDecimal cost = facts.sumOf(Set.of(Category.ACCOMMODATION));
        if (cost.signum() == 0) {
            return;
        }
        BigDecimal limit = policy.accommodationLimitPerNight();
        if (facts.nights() < 1 && !isWithin(cost, limit)) {
            findings.add(review("accommodation costs " + eur(cost) + " but the number of nights is not stated",
                    "find out the price per night (limit " + eur(limit) + ")"));
            return;
        }
        BigDecimal perNight = cost.divide(BigDecimal.valueOf(Math.max(1, facts.nights())), 2, RoundingMode.HALF_UP);
        findings.add(isWithin(perNight, limit)
                ? approved(within("accommodation per night", perNight, limit))
                : rejected(over("accommodation per night", perNight, limit)));
    }

    private void checkPurchases(DocumentFacts facts, List<Finding> findings) {
        BigDecimal cost = facts.sumOf(PURCHASES);
        if (cost.signum() == 0) {
            return;
        }
        String names = PURCHASES.stream()
                .filter(category -> facts.sumOf(Set.of(category)).signum() != 0)
                .sorted()
                .map(Category::label)
                .collect(Collectors.joining(", "));
        findings.add(isWithin(cost, policy.purchaseLimit())
                ? approved(within(names, cost, policy.purchaseLimit()))
                : review(over(names, cost, policy.purchaseLimit()),
                        "confirm that the purchase is needed and the price is justified"));
    }

    private static void checkPurpose(Claim claim, DocumentFacts facts, List<Finding> findings) {
        if (facts.isOnlyPublicTransport()) {
            findings.add(approved("public transport is always approved"));
            return;
        }
        String subject = facts.has(TransportType.TAXI) ? "business purpose of the taxi ride" : "business purpose";
        String explanation = facts.purposeExplanation();
        findings.add(switch (facts.purpose()) {
            case CLEAR -> approved("the " + subject + " is clear: " + explanation);
            case UNCLEAR -> review("the " + subject + " is not clear: " + explanation,
                    "ask " + claim.employee() + " what was bought and why");
            case DOUBTFUL -> review("the " + subject + " is doubtful: " + explanation,
                    "ask " + claim.employee() + " to explain the purpose");
        });
    }

    private static boolean isWithin(BigDecimal value, BigDecimal limit) {
        return value.compareTo(limit) <= 0;
    }

    private static String within(String what, BigDecimal value, BigDecimal limit) {
        return what + ": " + eur(value) + " is within the limit of " + eur(limit);
    }

    private static String over(String what, BigDecimal value, BigDecimal limit) {
        return what + ": " + eur(value) + " is over the limit of " + eur(limit);
    }

    private static String eur(BigDecimal value) {
        return amount(value) + " EUR";
    }

    private static String amount(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
