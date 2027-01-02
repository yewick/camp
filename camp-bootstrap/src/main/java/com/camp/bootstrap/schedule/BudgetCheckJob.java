package com.camp.bootstrap.schedule;

import com.camp.cost.application.service.BudgetCheckAppService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;

/** 预算超支复核定时任务：每日 01:30 复核当月（覆盖补录预算、月中调预算等场景；通知侧按 project:month 去重）。 */
@Component
public class BudgetCheckJob {

    private static final Logger log = LoggerFactory.getLogger(BudgetCheckJob.class);

    private final BudgetCheckAppService budgetCheckAppService;

    public BudgetCheckJob(BudgetCheckAppService budgetCheckAppService) {
        this.budgetCheckAppService = budgetCheckAppService;
    }

    @Scheduled(cron = "0 30 1 * * *")
    public void checkCurrentMonth() {
        YearMonth month = YearMonth.now();
        log.info("[定时任务] 预算超支复核开始 month={}", month);
        try {
            var results = budgetCheckAppService.checkMonth(month.toString());
            long exceeded = results.stream().filter(r -> r.exceeded()).count();
            log.info("[定时任务] 预算超支复核结束 month={} budgets={} exceeded={}", month, results.size(), exceeded);
        } catch (Exception e) {
            log.error("[定时任务] 预算超支复核失败 month={}", month, e);
        }
    }
}
