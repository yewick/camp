package com.camp.cost.domain.model;

import com.camp.shared.model.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BudgetTest {

    private static final YearMonth M = YearMonth.of(2026, 12);

    @Test
    void validatesOnCreate() {
        assertThrows(IllegalArgumentException.class, () -> new Budget(null, " ", M, Money.of("100")));
        assertThrows(IllegalArgumentException.class, () -> new Budget(null, "p", null, Money.of("100")));
        assertThrows(IllegalArgumentException.class, () -> new Budget(null, "p", M, Money.of("0")));
        assertThrows(IllegalArgumentException.class, () -> new Budget(null, "p", M, null));
    }

    @Test
    void exceededOnlyWhenActualStrictlyGreater() {
        Budget budget = new Budget(1L, "p", M, Money.of("100.00"));
        assertFalse(budget.isExceededBy(Money.of("99.99")));
        assertFalse(budget.isExceededBy(Money.of("100.00")));
        assertTrue(budget.isExceededBy(Money.of("100.01")));
    }

    @Test
    void usageRateIsActualOverBudget() {
        Budget budget = new Budget(1L, "p", M, Money.of("200.00"));
        assertEquals(new BigDecimal("0.6000"), budget.usageRate(Money.of("120.00")));
        assertEquals(new BigDecimal("1.2500"), budget.usageRate(Money.of("250")));
        assertEquals(new BigDecimal("0.0000"), budget.usageRate(Money.ZERO));
    }

    @Test
    void withUpdateKeepsProject() {
        Budget budget = new Budget(1L, "p", M, Money.of("100.00"));
        Budget updated = budget.withUpdate(YearMonth.of(2027, 1), Money.of("150.00"));
        assertEquals(1L, updated.id());
        assertEquals("p", updated.project());
        assertEquals(YearMonth.of(2027, 1), updated.month());
        assertEquals(Money.of("150.00"), updated.limit());
    }
}
