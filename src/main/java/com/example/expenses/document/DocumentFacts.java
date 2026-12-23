package com.example.expenses.document;

import com.example.expenses.document.LineItem.Restriction;
import com.example.expenses.document.LineItem.TransportType;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What the AI read in one document. The AI fills in the facts and judges the purpose;
 * all arithmetic on the facts is done here, in code.
 *
 * @param nights     number of nights, 0 when the document does not state it
 * @param clientName the client named in the claim or on the document, or null
 */
public record DocumentFacts(
        DocumentType documentType,
        String documentNumber,
        String date,
        String currency,
        BigDecimal total,
        boolean fullyReadable,
        List<LineItem> lineItems,
        int nights,
        boolean mealWithClient,
        String clientName,
        String purposeExplanation,
        Purpose purpose) {

    public enum DocumentType { RECEIPT, INVOICE, TICKET, CREDIT_NOTE, OTHER }

    public enum Purpose { CLEAR, UNCLEAR, DOUBTFUL }

    public boolean isCreditNote() {
        return documentType == DocumentType.CREDIT_NOTE || total.signum() < 0;
    }

    public boolean isInEuro() {
        return "EUR".equalsIgnoreCase(currency);
    }

    public boolean isSameDocumentAs(DocumentFacts other) {
        return documentNumber != null
                && documentNumber.equals(other.documentNumber)
                && Objects.equals(date, other.date)
                && total.compareTo(other.total) == 0;
    }

    public boolean namesClient() {
        return clientName != null && !clientName.isBlank();
    }

    /** The category with the largest total amount. Refunds are negative, so size is compared. */
    public Category mainCategory() {
        return Arrays.stream(Category.values())
                .filter(category -> lineItems.stream().anyMatch(item -> item.category() == category))
                .max(Comparator.comparing(category -> sumOf(Set.of(category)).abs()))
                .orElse(Category.OTHER);
    }

    public BigDecimal sumOf(Collection<Category> categories) {
        return lineItems.stream()
                .filter(item -> categories.contains(item.category()))
                .map(LineItem::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal sumOfLineItems() {
        return sumOf(Set.of(Category.values()));
    }

    public List<String> itemsWith(Restriction restriction) {
        return lineItems.stream()
                .filter(item -> item.restriction() == restriction)
                .map(LineItem::description)
                .toList();
    }

    public boolean has(TransportType type) {
        return lineItems.stream().anyMatch(item -> item.transportType() == type);
    }

    public boolean isOnlyPublicTransport() {
        return !lineItems.isEmpty()
                && lineItems.stream().allMatch(item -> item.transportType() == TransportType.PUBLIC);
    }
}
