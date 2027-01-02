package com.camp.cost.application.dto;

import com.camp.shared.model.Money;

/**
 * 看板聚合单元：单月内 项目 × 资源类型 的费用合计，含 ROLLUP 小计/总计行。
 * project 为 null 表示全部项目（类型小计/总计行），resourceType 为 null 表示全部类型（项目小计/总计行）。
 */
public record CostBoardCell(String project, String resourceType, String billingMonth, Money total) {
}
