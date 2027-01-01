package com.camp.shared.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoneyTest {

    @Test
    void addAndCompare() {
        Money a = Money.of("100.005");
        Money b = Money.of("0.10");
        assertEquals("100.11", a.add(b).toString());
        assertTrue(Money.of("200").isGreaterThan(Money.of("199.99")));
        assertFalse(Money.ZERO.isGreaterThan(Money.of("0.01")));
    }
}
