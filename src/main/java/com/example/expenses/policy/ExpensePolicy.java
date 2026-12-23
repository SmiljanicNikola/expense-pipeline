package com.example.expenses.policy;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The limits from data/expense-policy.yml, in EUR and inclusive. */
@Validated
@ConfigurationProperties("policy")
public record ExpensePolicy(
        @NotNull @Positive BigDecimal mealLimit,
        @NotNull @Positive BigDecimal clientMealLimit,
        @NotNull @Positive BigDecimal accommodationLimitPerNight,
        @NotNull @Positive BigDecimal purchaseLimit) {
}
