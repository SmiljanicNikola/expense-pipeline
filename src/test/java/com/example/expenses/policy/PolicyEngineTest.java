package com.example.expenses.policy;

import static com.example.expenses.policy.Decision.APPROVED;
import static com.example.expenses.policy.Decision.MANUAL_REVIEW;
import static com.example.expenses.policy.Decision.REJECTED;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.expenses.claim.Claim;
import com.example.expenses.document.Category;
import com.example.expenses.document.DocumentFacts;
import com.example.expenses.document.DocumentFacts.DocumentType;
import com.example.expenses.document.DocumentFacts.Purpose;
import com.example.expenses.document.LineItem;
import com.example.expenses.document.LineItem.Restriction;
import com.example.expenses.document.LineItem.TransportType;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PolicyEngineTest {

    private final PolicyEngine engine = new PolicyEngine(new ExpensePolicy(
            new BigDecimal("30"), new BigDecimal("80"), new BigDecimal("120"), new BigDecimal("200")));

    @ParameterizedTest
    @CsvSource({
            "30.00, false,          , APPROVED",
            "30.01, false,          , REJECTED",
            "80.00, true,  Beta Ltd , APPROVED",
            "80.01, true,  Beta Ltd , REJECTED",
            "60.00, true,           , MANUAL_REVIEW",
            "80.01, true,           , REJECTED"})
    void mealLimits(String amount, boolean withClient, String clientName, Decision expected) {
        assertThat(decide(facts(0, withClient, clientName, Purpose.CLEAR, item(amount, Category.MEAL))))
                .isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "120.00, 1, APPROVED",
            "120.01, 1, REJECTED",
            "240.00, 2, APPROVED",
            "300.00, 2, REJECTED",
            "110.00, 0, APPROVED",
            "300.00, 0, MANUAL_REVIEW"})
    void accommodationLimitIsPerNight(String amount, int nights, Decision expected) {
        assertThat(decide(facts(nights, false, null, Purpose.CLEAR, item(amount, Category.ACCOMMODATION))))
                .isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "EQUIPMENT, 200.00, APPROVED",
            "EQUIPMENT, 200.01, MANUAL_REVIEW",
            "SOFTWARE,  480.00, MANUAL_REVIEW",
            "SERVICES,  200.01, MANUAL_REVIEW"})
    void purchaseLimit(Category category, String amount, Decision expected) {
        assertThat(decide(facts(0, false, null, Purpose.CLEAR, item(amount, category)))).isEqualTo(expected);
    }

    @Test
    void eachPartOfAMixedInvoiceHasItsOwnLimit() {
        DocumentFacts hotelInvoice = facts(1, false, null, Purpose.CLEAR,
                item("110.00", Category.ACCOMMODATION), item("20.00", Category.MEAL),
                item("10.00", Category.TRANSPORT));

        assertThat(decide(hotelInvoice)).isEqualTo(APPROVED);
        assertThat(hotelInvoice.mainCategory()).isEqualTo(Category.ACCOMMODATION);
    }

    @Test
    void mainCategoryHasTheLargestSumAndNotTheLargestLine() {
        DocumentFacts facts = facts(0, false, null, Purpose.CLEAR,
                item("50.00", Category.EQUIPMENT), item("30.00", Category.SOFTWARE),
                item("30.00", Category.SOFTWARE));

        assertThat(facts.mainCategory()).isEqualTo(Category.SOFTWARE);
    }

    @ParameterizedTest
    @CsvSource({"ALCOHOL", "PERSONAL"})
    void alcoholAndPersonalItemsAreRejected(Restriction restriction) {
        LineItem item = new LineItem("Item", new BigDecimal("5.00"), Category.MEAL,
                TransportType.NOT_TRANSPORT, restriction);

        assertThat(decide(facts(0, false, null, Purpose.CLEAR, item))).isEqualTo(REJECTED);
    }

    @ParameterizedTest
    @CsvSource({
            "PUBLIC, CLEAR,    APPROVED",
            "PUBLIC, UNCLEAR,  APPROVED",
            "TAXI,   CLEAR,    APPROVED",
            "TAXI,   DOUBTFUL, MANUAL_REVIEW"})
    void publicTransportIsAlwaysApprovedAndTaxiNeedsAPurpose(TransportType type, Purpose purpose, Decision expected) {
        LineItem ride = new LineItem("Ride", new BigDecimal("12.00"), Category.TRANSPORT, type, Restriction.NONE);

        assertThat(decide(facts(0, false, null, purpose, ride))).isEqualTo(expected);
    }

    @Test
    void unclearPurposeGoesToReview() {
        assertThat(decide(facts(0, false, null, Purpose.UNCLEAR, item("60.00", Category.SERVICES))))
                .isEqualTo(MANUAL_REVIEW);
    }

    @Test
    void claimedAmountMustMatchTheDocument() {
        DocumentFacts facts = facts(0, false, null, Purpose.CLEAR, item("10.00", Category.MEAL));

        Verdict verdict = engine.decide(claim("30.00"), facts, List.of());

        assertThat(verdict).isEqualTo(new Verdict(REJECTED,
                "The claim is for 30.00 EUR but the document shows 10.00 EUR."));
    }

    @Test
    void sameDocumentGoesToReviewAndNamesTheOtherClaim() {
        DocumentFacts facts = facts(0, false, null, Purpose.CLEAR, item("10.00", Category.MEAL));

        Verdict verdict = engine.decide(claim("10.00"), facts, List.of(claim("10.00")));

        assertThat(verdict).isEqualTo(new Verdict(MANUAL_REVIEW,
                "The same document is also attached to claim 1 (Ana, submitted 2026-12-01). "
                        + "Please check which claim is valid and pay it only once."));
    }

    @Test
    void creditNoteGoesToReview() {
        assertThat(decide(facts(0, false, null, Purpose.CLEAR, item("-20.00", Category.EQUIPMENT))))
                .isEqualTo(MANUAL_REVIEW);
    }

    @Test
    void brokenRuleIsStrongerThanAReview() {
        LineItem game = new LineItem("Video game", new BigDecimal("300.00"), Category.SOFTWARE,
                TransportType.NOT_TRANSPORT, Restriction.PERSONAL);

        assertThat(decide(facts(0, false, null, Purpose.DOUBTFUL, game))).isEqualTo(REJECTED);
    }

    @Test
    void factsThatDoNotAddUpGoToReview() {
        DocumentFacts wrongSum = document("EUR", "50.00", 0, false, null, Purpose.CLEAR, item("10.00", Category.MEAL));

        assertThat(decide(wrongSum)).isEqualTo(MANUAL_REVIEW);
    }

    @Test
    void foreignCurrencyGoesToReview() {
        DocumentFacts dinars = document("RSD", "10.00", 0, false, null, Purpose.CLEAR, item("10.00", Category.MEAL));

        assertThat(decide(dinars)).isEqualTo(MANUAL_REVIEW);
    }

    /** Decides a claim whose amount matches the document. */
    private Decision decide(DocumentFacts facts) {
        return engine.decide(claim(facts.total().toString()), facts, List.of()).decision();
    }

    private static Claim claim(String amount) {
        return new Claim("1", "Ana", "2026-12-01", new BigDecimal(amount), "Description", "document.pdf");
    }

    private static LineItem item(String amount, Category category) {
        return new LineItem("Item", new BigDecimal(amount), category, TransportType.NOT_TRANSPORT, Restriction.NONE);
    }

    private static DocumentFacts facts(int nights, boolean withClient, String clientName, Purpose purpose,
                                       LineItem... items) {
        BigDecimal total = List.of(items).stream().map(LineItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return document("EUR", total.toString(), nights, withClient, clientName, purpose, items);
    }

    private static DocumentFacts document(String currency, String total, int nights, boolean withClient,
                                          String clientName, Purpose purpose, LineItem... items) {
        return new DocumentFacts(DocumentType.RECEIPT, "1/2026", "2026-12-01", currency, new BigDecimal(total), true,
                List.of(items), nights, withClient, clientName, "the document fits the description", purpose);
    }
}
