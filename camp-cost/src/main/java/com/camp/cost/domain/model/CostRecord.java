package com.camp.cost.domain.model;

import com.camp.shared.model.Money;

import java.time.YearMonth;

/** 月度成本记录（一条 = 某项目某资源类型某月费用合计）。 */
public record CostRecord(
        Long id,
        String project,
        String department,
        String resourceType,
        YearMonth billingMonth,
        Money amount
) {
    public CostRecord {
        if (project == null || project.isBlank()) throw new IllegalArgumentException("project 不能为空");
        if (resourceType == null || resourceType.isBlank()) throw new IllegalArgumentException("resourceType 不能为空");
        if (billingMonth == null) throw new IllegalArgumentException("billingMonth 不能为空");
        if (amount == null) throw new IllegalArgumentException("amount 不能为空");
    }
}
