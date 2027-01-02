package com.camp.cost.application.service;

import com.camp.cost.application.port.CostJobLockPort;
import com.camp.cost.domain.model.CostRecord;
import com.camp.cost.domain.repository.CostRecordRepository;
import com.camp.shared.port.BillingPort;
import com.camp.shared.port.BillingPort.BillLine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 月度账单导入：拉 Mock 账单 → 整月覆盖写 cost_record → 立即做超支判定。
 * 同账期并发导入由 Redis 锁互斥（锁占用时跳过并返回 skipped=true）。
 */
@Service
public class CostImportAppService {

    private static final Logger log = LoggerFactory.getLogger(CostImportAppService.class);
    private static final Duration LOCK_TTL = Duration.ofMinutes(5);

    private final BillingPort billingPort;
    private final CostRecordRepository recordRepository;
    private final CostJobLockPort lockPort;
    private final BudgetCheckAppService budgetCheckAppService;
    private final TransactionTemplate transactionTemplate;

    public CostImportAppService(BillingPort billingPort, CostRecordRepository recordRepository,
                                CostJobLockPort lockPort, BudgetCheckAppService budgetCheckAppService,
                                TransactionTemplate transactionTemplate) {
        this.billingPort = billingPort;
        this.recordRepository = recordRepository;
        this.lockPort = lockPort;
        this.budgetCheckAppService = budgetCheckAppService;
        this.transactionTemplate = transactionTemplate;
    }

    public ImportSummary importMonth(YearMonth month) {
        ImportSummary[] summary = {new ImportSummary(month.toString(), 0, true)};
        boolean ran = lockPort.tryRun("camp:cost:import:" + month, LOCK_TTL, () -> {
            summary[0] = doImport(month);
            return summary[0].records();
        });
        if (!ran) {
            log.warn("[成本导入] 已有导入任务在执行，跳过本轮 month={}", month);
        }
        return summary[0];
    }

    private ImportSummary doImport(YearMonth month) {
        List<BillLine> lines = billingPort.fetchMonthlyBills(month.toString());
        List<CostRecord> records = new ArrayList<>(lines.size());
        for (BillLine line : lines) {
            records.add(new CostRecord(null, line.project(), line.department(),
                    line.resourceType().name(), month, line.amount()));
        }
        // 整月覆盖在独立事务内提交，之后再做超支判定，保证事件只在成本已落库后可被监听方读到
        transactionTemplate.executeWithoutResult(status -> recordRepository.replaceByMonth(month, records));
        Set<String> projects = new TreeSet<>();
        records.forEach(r -> projects.add(r.project()));
        log.info("[成本导入] month={} records={} projects={}", month, records.size(), projects);
        budgetCheckAppService.evaluate(month);
        return new ImportSummary(month.toString(), records.size(), false);
    }

    /** 导入摘要：records 写入行数，skipped 是否因锁占用跳过。 */
    public record ImportSummary(String month, int records, boolean skipped) {
    }
}
