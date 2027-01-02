package com.camp.cost.application.service;

import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.dto.CostTrendPoint;
import com.camp.cost.application.port.CostBoardQueryPort;
import com.camp.cost.domain.model.Budget;
import com.camp.cost.domain.repository.BudgetRepository;
import com.camp.cost.domain.repository.CostRecordRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CostBoardAppServiceTest {

    private static final YearMonth M = YearMonth.of(2026, 12);
    private static final String MONTH = "2026-12";

    private final List<String> calls = new ArrayList<>();
    private List<CostBoardCell> cells = List.of();
    private List<CostTrendPoint> points = List.of();
    private List<Budget> budgets = List.of();
    private Map<String, Money> actuals = Map.of();

    private CostBoardAppService service() {
        CostBoardQueryPort port = new CostBoardQueryPort() {
            public List<CostBoardCell> aggregateByProjectTypeMonth(YearMonth month, String project, String type) {
                calls.add("agg:" + month + ":" + project + ":" + type);
                return cells;
            }
            public List<CostTrendPoint> trendByMonth(YearMonth from, YearMonth to, String project, String type) {
                calls.add("trend:" + from + ":" + to + ":" + project + ":" + type);
                return points;
            }
        };
        BudgetRepository budgetRepo = new BudgetRepository() {
            public List<Budget> findAll() { return budgets; }
            public Optional<Budget> findById(Long id) { return Optional.empty(); }
            public Optional<Budget> findByProjectAndMonth(String p, YearMonth m) { return Optional.empty(); }
            public List<Budget> findByMonth(YearMonth m) { return budgets; }
            public Budget save(Budget b) { return b; }
            public void delete(Long id) { }
        };
        CostRecordRepository recordRepo = new CostRecordRepository() {
            public void replaceByMonth(YearMonth m, List<com.camp.cost.domain.model.CostRecord> r) { }
            public Map<String, Money> sumByProject(YearMonth m) { return actuals; }
            public List<com.camp.cost.domain.model.CostRecord> findByMonth(YearMonth m) { return List.of(); }
        };
        return new CostBoardAppService(port, budgetRepo, recordRepo);
    }

    @Test
    void boardPassesFiltersAndFiltersRollup() {
        cells = List.of(
                new CostBoardCell("p1", "ECS", MONTH, Money.of("680.00")),
                new CostBoardCell("p1", null, MONTH, Money.of("680.00")),
                new CostBoardCell(null, "ECS", MONTH, Money.of("680.00")),
                new CostBoardCell(null, null, MONTH, Money.of("680.00")));
        CostBoardAppService svc = service();

        assertEquals(4, svc.board(M, " p1 ", ResourceType.ECS, true).size());
        assertEquals(List.of("agg:2026-12:p1:ECS"), calls);

        List<CostBoardCell> detailsOnly = svc.board(M, null, null, false);
        assertEquals(1, detailsOnly.size());
        assertEquals("p1", detailsOnly.get(0).project());
        assertEquals("agg:2026-12:null:null", calls.get(1));
    }

    @Test
    void trendValidatesRangeAndBudgetUsageComputesRate() {
        points = List.of(new CostTrendPoint("2026-11", Money.of("100.00")),
                new CostTrendPoint("2026-12", Money.of("250.00")));
        budgets = List.of(new Budget(1L, "p1", M, Money.of("200.00")),
                new Budget(2L, "p2", M, Money.of("500.00")));
        actuals = Map.of("p1", Money.of("250.00"));
        CostBoardAppService svc = service();

        assertEquals(2, svc.trend(YearMonth.of(2026, 11), M, null, ResourceType.ECS).size());
        assertThrows(IllegalArgumentException.class,
                () -> svc.trend(M, YearMonth.of(2026, 11), null, null));

        var usage = svc.budgetUsage(M, null);
        assertEquals(2, usage.size());
        assertTrue(usage.get(0).exceeded());
        assertEquals(Money.of("250.00"), usage.get(0).actual());
        assertEquals(new java.math.BigDecimal("1.2500"), usage.get(0).usageRate());
        assertEquals(Money.ZERO, usage.get(1).actual());
        assertEquals(1, svc.budgetUsage(M, "p2").size());
    }
}
