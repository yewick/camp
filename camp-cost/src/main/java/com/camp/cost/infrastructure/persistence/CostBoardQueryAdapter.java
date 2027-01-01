package com.camp.cost.infrastructure.persistence;

import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.port.CostBoardQueryPort;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/** MyBatis 适配器：实现看板聚合查询出站端口。 */
@Repository
public class CostBoardQueryAdapter implements CostBoardQueryPort {

    private final CostAggQueryMapper mapper;

    public CostBoardQueryAdapter(CostAggQueryMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<CostBoardCell> aggregateByProjectTypeMonth(String month) {
        return mapper.aggregateByProjectTypeMonth(month == null ? Map.of() : Map.of("month", month));
    }
}
