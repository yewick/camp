package com.camp.cost.application.service;

import com.camp.cost.domain.model.Budget;
import com.camp.cost.domain.repository.BudgetRepository;
import com.camp.shared.model.Money;
import com.camp.shared.model.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;

/** 预算管理：项目月度预算的增删改查（同项目同月唯一）。 */
@Service
public class BudgetAppService {

    private static final Logger log = LoggerFactory.getLogger(BudgetAppService.class);

    private final BudgetRepository repository;

    public BudgetAppService(BudgetRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<Budget> list(YearMonth month) {
        List<Budget> budgets = month == null ? repository.findAll() : repository.findByMonth(month);
        log.debug("[查询] 预算列表 month={} count={}", month, budgets.size());
        return budgets;
    }

    @Transactional(readOnly = true)
    public Budget getById(Long id) {
        Budget budget = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("预算不存在: " + id));
        log.debug("[查询] 预算详情 id={} project={} month={}", id, budget.project(), budget.month());
        return budget;
    }

    @Transactional
    public Budget create(String project, String month, String amount) {
        YearMonth ym = BudgetCheckAppService.parseMonth(month, "month");
        Money limit = parseAmount(amount);
        Budget budget = new Budget(null, project, ym, limit);
        repository.findByProjectAndMonth(project, ym).ifPresent(existing -> {
            throw new IllegalStateException("该项目当月预算已存在: " + project + " " + ym);
        });
        budget = repository.save(budget);
        log.info("[新增] 预算 id={} project={} month={} amount={}", budget.id(), project, ym, limit);
        return budget;
    }

    @Transactional
    public Budget update(Long id, String month, String amount) {
        Budget budget = getById(id);
        YearMonth ym = month == null ? budget.month() : BudgetCheckAppService.parseMonth(month, "month");
        Money limit = amount == null ? budget.limit() : parseAmount(amount);
        if (!ym.equals(budget.month())) {
            repository.findByProjectAndMonth(budget.project(), ym).ifPresent(existing -> {
                if (!existing.id().equals(id)) {
                    throw new IllegalStateException("该项目当月预算已存在: " + budget.project() + " " + ym);
                }
            });
        }
        Budget updated = repository.save(budget.withUpdate(ym, limit));
        log.info("[修改] 预算 id={} project={} month={} amount={}", id, updated.project(), ym, limit);
        return updated;
    }

    @Transactional
    public void delete(Long id) {
        Budget budget = getById(id);
        repository.delete(id);
        log.info("[删除] 预算 id={} project={} month={}", id, budget.project(), budget.month());
    }

    private Money parseAmount(String amount) {
        if (amount == null) throw new IllegalArgumentException("amount 不能为空");
        try {
            return Money.of(amount.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("amount 格式非法: " + amount);
        }
    }
}
