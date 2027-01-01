package com.camp.cost.infrastructure.persistence;

import com.camp.cost.application.dto.CostBoardCell;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface CostAggQueryMapper {

    /** 项目 × 资源类型 × 月份 多维聚合（含 ROLLUP 小计）。 */
    List<CostBoardCell> aggregateByProjectTypeMonth(Map<String, Object> params);
}
