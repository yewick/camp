package com.camp.cost.application.service;

import com.camp.cost.application.port.CostJobLockPort;
import com.camp.cost.domain.model.Budget;
import com.camp.cost.domain.model.CostRecord;
import com.camp.cost.domain.repository.BudgetRepository;
import com.camp.cost.domain.repository.CostRecordRepository;
import com.camp.shared.event.BudgetExceededEvent;
import com.camp.shared.model.Money;
import com.camp.shared.port.BillingPort;
import com.camp.shared.port.BillingPort.BillLine;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CostImportAppServiceTest {

    private static final YearMonth M = YearMonth.of(2026, 12);

    private final Map<YearMonth, List<CostRecord>> stored = new LinkedHashMap<>();
    private final List<Object> events = new ArrayList<>();
    private final List<Budget> budgets = new ArrayList<>();
    private List<BillLine> bills = List.of();
    private boolean lockFree = true;
    private int replaceCalls = 0;

    private CostRecordRepository recordRepo() {
        return new CostRecordRepository() {
            public void replaceByMonth(YearMonth month, List<CostRecord> records) {
                replaceCalls++;
                stored.put(month, new ArrayList<>(records));
            }
            public Map<String, Money> sumByProject(YearMonth month) {
                Map<String, Money> sum = new LinkedHashMap<>();
                for (CostRecord r : stored.getOrDefault(month, List.of())) {
                    sum.merge(r.project(), r.amount(), Money::add);
                }
                return sum;
            }
            public List<CostRecord> findByMonth(YearMonth month) { return stored.getOrDefault(month, List.of()); }
        };
    }

    private BudgetRepository budgetRepo() {
        return new BudgetRepository() {
            public List<Budget> findAll() { return budgets; }
            public Optional<Budget> findById(Long id) { return Optional.empty(); }
            public Optional<Budget> findByProjectAndMonth(String p, YearMonth m) { return Optional.empty(); }
            public List<Budget> findByMonth(YearMonth m) {
                return budgets.stream().filter(b -> b.month().equals(m)).toList();
            }
            public Budget save(Budget b) { return b; }
            public void delete(Long id) { }
        };
    }

    private CostImportAppService service() {
        CostJobLockPort lock = (key, ttl, task) -> {
            if (!lockFree) return false;
            task.get();
            return true;
        };
        ApplicationEventPublisher publisher = events::add;
        CostRecordRepository recordRepo = recordRepo();
        BudgetCheckAppService checker = new BudgetCheckAppService(budgetRepo(), recordRepo, lock, publisher, "finance");
        BillingPort billing = month -> bills;
        TransactionTemplate tx = new TransactionTemplate() {
            @Override
            public <T> T execute(org.springframework.transaction.support.TransactionCallback<T> action) {
                return action.doInTransaction(null);
            }
        };
        return new CostImportAppService(billing, recordRepo, lock, checker, tx);
    }

    @Test
    void importReplacesMonthAndPublishesBudgetExceeded() {
        bills = List.of(
                new BillLine("order-platform", null, ResourceType.ECS, Money.of("680.00")),
                new BillLine("order-platform", null, ResourceType.RDS, Money.of("1450.00")),
                new BillLine("未分配", null, ResourceType.SLB, Money.of("320.00")));
        budgets.add(new Budget(1L, "order-platform", M, Money.of("2000.00")));

        var summary = service().importMonth(M);

        assertFalse(summary.skipped());
        assertEquals(3, summary.records());
        assertEquals(3, stored.get(M).size());
        assertEquals(1, replaceCalls);
        // 超支：2130 > 2000
        assertEquals(1, events.size());
        BudgetExceededEvent e = (BudgetExceededEvent) events.get(0);
        assertEquals("order-platform", e.project());
        assertEquals(Money.of("2130.00"), e.actual());
        assertEquals(Money.of("2000.00"), e.budget());
    }

    @Test
    void reimportSameMonthOverwrites() {
        bills = List.of(new BillLine("p", null, ResourceType.ECS, Money.of("100.00")));
        CostImportAppService svc = service();
        svc.importMonth(M);
        bills = List.of(new BillLine("p", null, ResourceType.ECS, Money.of("50.00")),
                new BillLine("q", null, ResourceType.OSS, Money.of("30.00")));

        svc.importMonth(M);

        assertEquals(2, stored.get(M).size());
        assertEquals(2, replaceCalls);
        assertTrue(stored.get(M).stream().allMatch(r -> r.billingMonth().equals(M)));
    }

    @Test
    void skippedWhenLockOccupied() {
        bills = List.of(new BillLine("p", null, ResourceType.ECS, Money.of("100.00")));
        lockFree = false;

        var summary = service().importMonth(M);

        assertTrue(summary.skipped());
        assertTrue(stored.isEmpty());
    }

    @Test
    void recordValidatesRequiredFields() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new CostRecord(null, " ", null, "ECS", M, Money.of("1")));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new CostRecord(null, "p", null, "ECS", null, Money.of("1")));
    }
}
