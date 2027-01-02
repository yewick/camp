package com.camp.cost.application.service;

import com.camp.cost.application.dto.BudgetCheckResult;
import com.camp.cost.application.port.CostJobLockPort;
import com.camp.cost.domain.model.Budget;
import com.camp.cost.domain.repository.BudgetRepository;
import com.camp.cost.domain.repository.CostRecordRepository;
import com.camp.shared.event.BudgetExceededEvent;
import com.camp.shared.model.Money;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BudgetCheckAppServiceTest {

    private static final YearMonth M = YearMonth.of(2026, 12);

    private final List<Budget> budgets = new ArrayList<>();
    private Map<String, Money> actuals = Map.of();
    private final List<Object> events = new ArrayList<>();
    private boolean lockFree = true;

    private BudgetCheckAppService service() {
        BudgetRepository budgetRepo = new BudgetRepository() {
            public List<Budget> findAll() { return budgets; }
            public Optional<Budget> findById(Long id) { return Optional.empty(); }
            public Optional<Budget> findByProjectAndMonth(String p, YearMonth m) { return Optional.empty(); }
            public List<Budget> findByMonth(YearMonth m) {
                return budgets.stream().filter(b -> b.month().equals(m)).toList();
            }
            public Budget save(Budget b) { return b; }
            public void delete(Long id) { }
        };
        CostRecordRepository recordRepo = new CostRecordRepository() {
            public void replaceByMonth(YearMonth m, List<com.camp.cost.domain.model.CostRecord> r) { }
            public Map<String, Money> sumByProject(YearMonth m) { return actuals; }
            public List<com.camp.cost.domain.model.CostRecord> findByMonth(YearMonth m) { return List.of(); }
        };
        CostJobLockPort lock = (key, ttl, task) -> {
            if (!lockFree) return false;
            task.get();
            return true;
        };
        ApplicationEventPublisher publisher = events::add;
        return new BudgetCheckAppService(budgetRepo, recordRepo, lock, publisher, "finance");
    }

    @Test
    void exceededBudgetPublishesEventAndReportsUsage() {
        budgets.add(new Budget(1L, "order-platform", M, Money.of("2000.00")));
        actuals = Map.of("order-platform", Money.of("2500.00"), "other", Money.of("999.00"));

        List<BudgetCheckResult> results = service().checkMonth("2026-12");

        assertEquals(1, results.size());
        BudgetCheckResult r = results.get(0);
        assertTrue(r.exceeded());
        assertEquals(new BigDecimal("1.2500"), r.usageRate());
        assertEquals(Money.of("2500.00"), r.actual());
        assertEquals(1, events.size());
        BudgetExceededEvent e = (BudgetExceededEvent) events.get(0);
        assertEquals("order-platform", e.project());
        assertEquals("2026-12", e.month());
        assertEquals(Money.of("2000.00"), e.budget());
        assertEquals(Money.of("2500.00"), e.actual());
        assertEquals("finance", e.receiver());
    }

    @Test
    void notExceededAndProjectWithoutCostDoNotPublish() {
        budgets.add(new Budget(1L, "a", M, Money.of("100.00")));
        budgets.add(new Budget(2L, "b", M, Money.of("3000.00")));
        budgets.add(new Budget(3L, "c", M, Money.of("500.00")));
        actuals = Map.of("a", Money.of("100.00"), "b", Money.of("1200.00"));

        List<BudgetCheckResult> results = service().checkMonth("2026-12");

        assertEquals(3, results.size());
        assertTrue(results.stream().noneMatch(BudgetCheckResult::exceeded));
        assertTrue(events.isEmpty());
        BudgetCheckResult noCost = results.stream().filter(x -> x.project().equals("c")).findFirst().orElseThrow();
        assertEquals(Money.ZERO, noCost.actual());
        assertFalse(noCost.exceeded());
    }

    @Test
    void skippedWhenLockOccupiedAndBadMonthRejected() {
        budgets.add(new Budget(1L, "a", M, Money.of("1.00")));
        lockFree = false;
        assertTrue(service().checkMonth("2026-12").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service().checkMonth("2026/12"));
        assertThrows(IllegalArgumentException.class, () -> service().checkMonth(""));
    }
}
