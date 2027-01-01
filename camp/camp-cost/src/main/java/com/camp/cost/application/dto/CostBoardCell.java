package com.camp.cost.application.dto;

import java.math.BigDecimal;

/** 看板聚合单元：项目 × 资源类型 × 月份（含 ROLLUP 小计行），金额由应用层转 Money。 */
public record CostBoardCell(String project, String resourceType, String billingMonth, BigDecimal total) {
}
