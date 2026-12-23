package com.example.expenses.document;

import java.util.Locale;

public enum Category {
    MEAL, TRANSPORT, ACCOMMODATION, EQUIPMENT, SOFTWARE, SERVICES, OTHER;

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
