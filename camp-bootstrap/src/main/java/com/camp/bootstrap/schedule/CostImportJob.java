package com.camp.bootstrap.schedule;

import com.camp.cost.application.service.CostImportAppService;
import com.camp.cost.application.service.CostImportAppService.ImportSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;

/** 月度账单导入定时任务：每月 1 日 01:10 导入上个自然月账单，并立即做超支判定。 */
@Component
public class CostImportJob {

    private static final Logger log = LoggerFactory.getLogger(CostImportJob.class);

    private final CostImportAppService costImportAppService;

    public CostImportJob(CostImportAppService costImportAppService) {
        this.costImportAppService = costImportAppService;
    }

    @Scheduled(cron = "0 10 1 1 * *")
    public void importLastMonth() {
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        log.info("[定时任务] 成本导入开始 month={}", lastMonth);
        try {
            ImportSummary summary = costImportAppService.importMonth(lastMonth);
            log.info("[定时任务] 成本导入结束 month={} records={} skipped={}",
                    summary.month(), summary.records(), summary.skipped());
        } catch (Exception e) {
            log.error("[定时任务] 成本导入失败 month={}", lastMonth, e);
        }
    }
}
