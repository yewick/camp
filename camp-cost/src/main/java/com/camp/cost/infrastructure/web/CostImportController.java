package com.camp.cost.infrastructure.web;

import com.camp.cost.application.service.BudgetCheckAppService;
import com.camp.cost.application.service.CostImportAppService;
import com.camp.cost.application.service.CostImportAppService.ImportSummary;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequestMapping("/api/cost")
public class CostImportController {

    private final CostImportAppService costImportAppService;

    public CostImportController(CostImportAppService costImportAppService) {
        this.costImportAppService = costImportAppService;
    }

    /** 手动触发月度账单导入：?month=2026-12（缺省为上个自然月）；同月重复导入覆盖。 */
    @PostMapping("/import")
    public ImportSummary importMonth(@RequestParam(required = false) String month) {
        YearMonth ym = month == null
                ? YearMonth.now().minusMonths(1)
                : BudgetCheckAppService.parseMonth(month, "month");
        return costImportAppService.importMonth(ym);
    }
}
