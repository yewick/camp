package com.camp.idle.domain.service;

import com.camp.idle.domain.model.DailyMetric;
import com.camp.idle.domain.model.IdleRule;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdleDetectionServiceTest {

    private final IdleDetectionService service = new IdleDetectionService();
    private final IdleRule rule = new IdleRule(3, 5.0, 10);

    private List<DailyMetric> days(double cpu, int conn) {
        LocalDate today = LocalDate.of(2027, 1, 1);
        return IntStream.range(0, 5)
                .mapToObj(i -> new DailyMetric(today.minusDays(i), cpu, conn))
                .toList();
    }

    @Test
    void idleWhenAllRecentDaysBelowThreshold() {
        assertTrue(service.isIdle(rule, days(4.9, 9)));
    }

    @Test
    void notIdleWhenOneRecentDaySpikes() {
        List<DailyMetric> metrics = new java.util.ArrayList<>(days(1.0, 1));
        metrics.set(0, new DailyMetric(LocalDate.of(2027, 1, 1), 30.0, 1));
        assertFalse(service.isIdle(rule, metrics));
    }

    @Test
    void spikeOutsideWindowIsIgnored() {
        List<DailyMetric> metrics = new java.util.ArrayList<>(days(1.0, 1));
        metrics.set(4, new DailyMetric(LocalDate.of(2026, 12, 28), 30.0, 1));
        assertTrue(service.isIdle(rule, metrics));
    }

    @Test
    void notIdleWhenHistoryTooShort() {
        List<DailyMetric> twoDays = days(1.0, 1).subList(0, 2);
        assertFalse(service.isIdle(rule, twoDays));
    }

    @Test
    void ruleValidatesThresholds() {
        assertThrows(IllegalArgumentException.class, () -> new IdleRule(0, 5, 10));
        assertThrows(IllegalArgumentException.class, () -> new IdleRule(3, 120, 10));
    }
}
