package com.camp.cost.domain.model;

import com.camp.shared.model.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

/** 部门/项目月度预算聚合。业务唯一键：(project, month)。 */
public record Budget(Long id, String project, YearMonth month, Money limit) {

    public Budget {
        if (project == null || project.isBlank()) throw new IllegalArgumentException("project 不能为空");
        if (month == null) throw new IllegalArgumentException("month 不能为空");
        if (limit == null || limit.amount().signum() <= 0) throw new IllegalArgumentException("预算金额必须 > 0");
    }

    /** 实际费用是否超出预算（等于预算不算超支）。 */
    public boolean isExceededBy(Money actual) {
        return actual.isGreaterThan(limit);
    }

    /** 预算达成率 = 实际 / 预算，保留 4 位小数（1.2500 表示 125%）；预算为 0 时不可能出现（构造校验 > 0）。 */
    public BigDecimal usageRate(Money actual) {
        return actual.amount().divide(limit.amount(), 4, RoundingMode.HALF_UP);
    }

    /** 修改预算：项目不可变，可改月份与金额。 */
    public Budget withUpdate(YearMonth targetMonth, Money newLimit) {
        return new Budget(id, project, targetMonth, newLimit);
    }
}
