package com.camp.cost.domain.model;

import com.camp.shared.model.Money;

import java.time.YearMonth;

/** 部门/项目月度预算聚合。 */
public record Budget(Long id, String project, YearMonth month, Money limit) {

    public boolean isExceededBy(Money actual) {
        return actual.isGreaterThan(limit);
    }
}
