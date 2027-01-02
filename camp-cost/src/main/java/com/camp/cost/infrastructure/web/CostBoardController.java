package com.camp.cost.infrastructure.web;

import com.camp.cost.application.dto.BudgetUsage;
import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.dto.CostTrendPoint;
import com.camp.cost.application.service.BudgetCheckAppService;
import com.camp.cost.application.service.CostBoardAppService;
import com.camp.shared.port.ResourceType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/cost")
public class CostBoardController {

    private final CostBoardAppService costBoardAppService;

    public CostBoardController(CostBoardAppService costBoardAppService) {
        this.costBoardAppService = costBoardAppService;
    }

    /** 单月看板：?month=2026-12&project=&resourceType=&includeRollup=true（默认含 ROLLUP 小计/总计行）。 */
    @GetMapping("/board")
    public List<CostBoardCell> board(@RequestParam(required = false) String month,
                                     @RequestParam(required = false) String project,
                                     @RequestParam(required = false) String resourceType,
                                     @RequestParam(defaultValue = "true") boolean includeRollup) {
        YearMonth ym = month == null ? YearMonth.now() : BudgetCheckAppService.parseMonth(month, "month");
        return costBoardAppService.board(ym, project, parseType(resourceType), includeRollup);
    }

    /** 按月趋势：?from=2026-07&to=2026-12&project=&resourceType=（缺省近 6 个月）。 */
    @GetMapping("/trend")
    public List<CostTrendPoint> trend(@RequestParam(required = false) String from,
                                      @RequestParam(required = false) String to,
                                      @RequestParam(required = false) String project,
                                      @RequestParam(required = false) String resourceType) {
        YearMonth end = to == null ? YearMonth.now() : BudgetCheckAppService.parseMonth(to, "to");
        YearMonth start = from == null ? end.minusMonths(5) : BudgetCheckAppService.parseMonth(from, "from");
        return costBoardAppService.trend(start, end, project, parseType(resourceType));
    }

    /** 预算达成率：?month=2026-12&project=。 */
    @GetMapping("/budget-usage")
    public List<BudgetUsage> budgetUsage(@RequestParam(required = false) String month,
                                         @RequestParam(required = false) String project) {
        YearMonth ym = month == null ? YearMonth.now() : BudgetCheckAppService.parseMonth(month, "month");
        return costBoardAppService.budgetUsage(ym, project);
    }

    static ResourceType parseType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ResourceType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("resourceType 非法（可选 ECS/RDS/OSS/SLB）: " + value);
        }
    }
}
