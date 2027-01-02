package com.camp.cost.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface CostAggQueryMapper {

    /** 单月 项目 × 资源类型 多维聚合（含 ROLLUP 小计/总计行）；ROLLUP 行维度以哨兵值 '__ALL__' 返回。 */
    List<Map<String, Object>> aggregateByProjectTypeMonth(Map<String, Object> params);

    /** 按月趋势：每行 {month, total}。 */
    List<Map<String, Object>> trendByMonth(Map<String, Object> params);
}
