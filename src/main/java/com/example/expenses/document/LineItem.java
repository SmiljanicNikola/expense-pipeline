package com.example.expenses.document;

import java.math.BigDecimal;

public record LineItem(
        String description,
        BigDecimal amount,
        Category category,
        TransportType transportType,
        Restriction restriction) {

    public enum TransportType { PUBLIC, TAXI, OTHER, NOT_TRANSPORT }

    public enum Restriction { NONE, ALCOHOL, PERSONAL }
}
