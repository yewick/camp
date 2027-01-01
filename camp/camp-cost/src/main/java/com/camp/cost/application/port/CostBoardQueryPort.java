package com.camp.cost.application.port;

import com.camp.cost.application.dto.CostBoardCell;

import java.util.List;

/** 出站端口：看板聚合查询。由 infrastructure 的 MyBatis 适配器实现。 */
public interface CostBoardQueryPort {

    List<CostBoardCell> aggregateByProjectTypeMonth(String month);
}
