package com.camp.cost.application.dto;

import com.camp.shared.model.Money;

import java.math.BigDecimal;

/** 看板预算达成率行：某项目某月 预算 / 实际 / 达成率。 */
public record BudgetUsage(
        String project,
        String month,
        Money budget,
        Money actual,
        BigDecimal usageRate,
        boolean exceeded
) {
}
