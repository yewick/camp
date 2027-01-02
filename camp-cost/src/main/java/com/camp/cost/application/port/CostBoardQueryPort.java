package com.camp.cost.application.port;

import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.dto.CostTrendPoint;

import java.time.YearMonth;
import java.util.List;

/**
 * 出站端口：看板聚合查询。由 infrastructure 的 MyBatis 适配器实现。
 * 返回的维度值 null 表示“全部”（ROLLUP 小计/总计行）。
 */
public interface CostBoardQueryPort {

    /** 单月 项目 × 资源类型 聚合（含 ROLLUP 小计/总计行）。project/resourceType 为 null 表示不过滤。 */
    List<CostBoardCell> aggregateByProjectTypeMonth(YearMonth month, String project, String resourceType);

    /** 按月趋势：from..to 闭区间内每月总额；project/resourceType 为 null 表示不过滤。 */
    List<CostTrendPoint> trendByMonth(YearMonth from, YearMonth to, String project, String resourceType);
}
