package com.camp.cost.application.service;

import com.camp.cost.application.dto.BudgetUsage;
import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.dto.CostTrendPoint;
import com.camp.cost.application.port.CostBoardQueryPort;
import com.camp.cost.domain.model.Budget;
import com.camp.cost.domain.repository.BudgetRepository;
import com.camp.cost.domain.repository.CostRecordRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.ResourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/** 成本看板应用服务：项目 × 资源类型 × 月份 多维聚合、趋势与预算达成率。 */
@Service
public class CostBoardAppService {

    private static final Logger log = LoggerFactory.getLogger(CostBoardAppService.class);

    private final CostBoardQueryPort costBoardQueryPort;
    private final BudgetRepository budgetRepository;
    private final CostRecordRepository costRecordRepository;

    public CostBoardAppService(CostBoardQueryPort costBoardQueryPort, BudgetRepository budgetRepository,
                               CostRecordRepository costRecordRepository) {
        this.costBoardQueryPort = costBoardQueryPort;
        this.budgetRepository = budgetRepository;
        this.costRecordRepository = costRecordRepository;
    }

    /** 单月看板：含 ROLLUP 小计/总计行（project 或 resourceType 为 null）；includeRollup=false 时仅明细行。 */
    public List<CostBoardCell> board(YearMonth month, String project, ResourceType resourceType,
                                     boolean includeRollup) {
        List<CostBoardCell> cells = costBoardQueryPort.aggregateByProjectTypeMonth(
                month, blankToNull(project), resourceType == null ? null : resourceType.name());
        List<CostBoardCell> result = includeRollup
                ? cells
                : cells.stream().filter(c -> c.project() != null && c.resourceType() != null).toList();
        log.debug("[查询] 成本看板 month={} project={} type={} rollup={} cells={}",
                month, project, resourceType, includeRollup, result.size());
        return result;
    }

    /** 按月趋势：from..to 闭区间；支持按项目、类型筛选。 */
    public List<CostTrendPoint> trend(YearMonth from, YearMonth to, String project, ResourceType resourceType) {
        if (from.isAfter(to)) throw new IllegalArgumentException("from 不能晚于 to");
        List<CostTrendPoint> points = costBoardQueryPort.trendByMonth(
                from, to, blankToNull(project), resourceType == null ? null : resourceType.name());
        log.debug("[查询] 成本趋势 from={} to={} project={} type={} points={}",
                from, to, project, resourceType, points.size());
        return points;
    }

    /** 预算达成率：某月各项目 预算 / 实际 / 达成率；project 非空时只返回该项目。 */
    public List<BudgetUsage> budgetUsage(YearMonth month, String project) {
        List<Budget> budgets = budgetRepository.findByMonth(month);
        Map<String, Money> actuals = costRecordRepository.sumByProject(month);
        String prj = blankToNull(project);
        List<BudgetUsage> usages = budgets.stream()
                .filter(b -> prj == null || b.project().equals(prj))
                .map(b -> {
                    Money actual = actuals.getOrDefault(b.project(), Money.ZERO);
                    return new BudgetUsage(b.project(), month.toString(), b.limit(), actual,
                            b.usageRate(actual), b.isExceededBy(actual));
                })
                .toList();
        log.debug("[查询] 预算达成率 month={} project={} rows={}", month, project, usages.size());
        return usages;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
