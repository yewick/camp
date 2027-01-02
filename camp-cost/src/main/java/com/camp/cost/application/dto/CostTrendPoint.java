package com.camp.cost.application.dto;

import com.camp.shared.model.Money;

/** 成本趋势点：某月费用合计。 */
public record CostTrendPoint(String month, Money total) {
}
