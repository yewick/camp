package com.camp.cost.application.dto;

import com.camp.shared.model.Money;

import java.math.BigDecimal;

/** 超支判定结果：某项目某月预算 vs 实际。 */
public record BudgetCheckResult(
        Long budgetId,
        String project,
        String month,
        Money budget,
        Money actual,
        boolean exceeded,
        BigDecimal usageRate
) {
}
