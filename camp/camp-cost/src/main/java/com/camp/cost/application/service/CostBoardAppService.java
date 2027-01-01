package com.camp.cost.application.service;

import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.port.CostBoardQueryPort;
import org.springframework.stereotype.Service;

import java.util.List;

/** 成本看板应用服务：项目 × 资源类型 × 月份 多维聚合查询。 */
@Service
public class CostBoardAppService {

    private final CostBoardQueryPort costBoardQueryPort;

    public CostBoardAppService(CostBoardQueryPort costBoardQueryPort) {
        this.costBoardQueryPort = costBoardQueryPort;
    }

    public List<CostBoardCell> board(String month) {
        return costBoardQueryPort.aggregateByProjectTypeMonth(month);
    }
}
