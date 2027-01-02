package com.camp.cost.application.service;

import com.camp.cost.application.dto.BudgetCheckResult;
import com.camp.cost.application.port.CostJobLockPort;
import com.camp.cost.domain.model.Budget;
import com.camp.cost.domain.repository.BudgetRepository;
import com.camp.cost.domain.repository.CostRecordRepository;
import com.camp.shared.event.BudgetExceededEvent;
import com.camp.shared.model.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 预算超支判定：按月对比各项目预算与实际成本，超出即发布 {@link BudgetExceededEvent}。
 * 通知侧（NotificationListener）按 project:month 去重，重复判定不会重复提醒。
 */
@Service
public class BudgetCheckAppService {

    private static final Logger log = LoggerFactory.getLogger(BudgetCheckAppService.class);
    private static final String MONTH_FORMAT = "%02d";
    private static final String RECEIVER_PROPERTY = "camp.cost.budget-receiver";

    private final BudgetRepository budgetRepository;
    private final CostRecordRepository costRecordRepository;
    private final CostJobLockPort lockPort;
    private final ApplicationEventPublisher eventPublisher;
    private final String receiver;

    public BudgetCheckAppService(BudgetRepository budgetRepository, CostRecordRepository costRecordRepository,
                                 CostJobLockPort lockPort, ApplicationEventPublisher eventPublisher,
                                 @Value("${" + RECEIVER_PROPERTY + ":finance}") String receiver) {
        this.budgetRepository = budgetRepository;
        this.costRecordRepository = costRecordRepository;
        this.lockPort = lockPort;
        this.eventPublisher = eventPublisher;
        this.receiver = receiver;
    }

    /** 手动复核入口（带锁，避免并发重复发布）；锁占用时返回空列表。 */
    public List<BudgetCheckResult> checkMonth(String month) {
        YearMonth ym = parseMonth(month, "month");
        List<BudgetCheckResult>[] results = new List[]{List.of()};
        boolean ran = lockPort.tryRun("camp:cost:check:" + ym, Duration.ofMinutes(2), () -> {
            results[0] = evaluate(ym);
            return results[0].size();
        });
        if (!ran) {
            log.warn("[超支判定] 已有判定任务在执行，跳过本轮 month={}", ym);
        }
        return results[0];
    }

    /** 判定并发布事件（仅发布超支项目）。由导入链路在写库后直接调用，不再加锁。 */
    public List<BudgetCheckResult> evaluate(YearMonth month) {
        List<Budget> budgets = budgetRepository.findByMonth(month);
        if (budgets.isEmpty()) {
            log.debug("[超支判定] 无预算 month={}", month);
            return List.of();
        }
        Map<String, Money> actuals = costRecordRepository.sumByProject(month);
        String monthLabel = month.getYear() + "-" + String.format(MONTH_FORMAT, month.getMonthValue());
        List<BudgetCheckResult> results = new ArrayList<>(budgets.size());
        int exceeded = 0;
        for (Budget budget : budgets) {
            Money actual = actuals.getOrDefault(budget.project(), Money.ZERO);
            boolean isExceeded = budget.isExceededBy(actual);
            BigDecimal rate = budget.usageRate(actual);
            results.add(new BudgetCheckResult(budget.id(), budget.project(), monthLabel,
                    budget.limit(), actual, isExceeded, rate));
            if (isExceeded) {
                exceeded++;
                eventPublisher.publishEvent(new BudgetExceededEvent(
                        budget.project(), monthLabel, budget.limit(), actual, receiver));
                log.info("[超支判定] 超支 project={} month={} budget={} actual={} receiver={}",
                        budget.project(), monthLabel, budget.limit(), actual, receiver);
            }
        }
        log.info("[超支判定] 完成 month={} budgets={} exceeded={}", monthLabel, budgets.size(), exceeded);
        return results;
    }

    public static YearMonth parseMonth(String month, String name) {
        if (month == null || month.isBlank()) throw new IllegalArgumentException(name + " 不能为空");
        try {
            return YearMonth.parse(month.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException(name + " 格式非法（应为 yyyy-MM）: " + month);
        }
    }
}
