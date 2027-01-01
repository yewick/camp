package com.camp.cost.domain.model;

import com.camp.shared.model.Money;

import java.time.YearMonth;

/** 月度成本记录（一条 = 某资源某月费用）。 */
public record CostRecord(
        Long id,
        String project,
        String department,
        String resourceType,
        YearMonth billingMonth,
        Money amount
) {
}
