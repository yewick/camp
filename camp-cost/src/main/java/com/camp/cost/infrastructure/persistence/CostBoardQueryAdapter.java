package com.camp.cost.infrastructure.persistence;

import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.dto.CostTrendPoint;
import com.camp.cost.application.port.CostBoardQueryPort;
import com.camp.shared.model.Money;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** MyBatis 适配器：实现看板聚合查询出站端口，负责 __ALL__ 哨兵 → null 与金额转 Money、账期转每月 1 日。 */
@Repository
public class CostBoardQueryAdapter implements CostBoardQueryPort {

    static final String ALL = "__ALL__";

    private final CostAggQueryMapper mapper;

    public CostBoardQueryAdapter(CostAggQueryMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<CostBoardCell> aggregateByProjectTypeMonth(YearMonth month, String project, String resourceType) {
        Map<String, Object> params = new HashMap<>();
        params.put("month", Date.valueOf(month.atDay(1)));
        params.put("project", project);
        params.put("resourceType", resourceType);
        String monthLabel = month.toString();
        return mapper.aggregateByProjectTypeMonth(params).stream()
                .map(row -> new CostBoardCell(
                        dimension(row.get("project")),
                        dimension(row.get("resourceType")),
                        monthLabel,
                        Money.of(toBigDecimal(row.get("total")))))
                .toList();
    }

    @Override
    public List<CostTrendPoint> trendByMonth(YearMonth from, YearMonth to, String project, String resourceType) {
        Map<String, Object> params = new HashMap<>();
        params.put("from", Date.valueOf(from.atDay(1)));
        params.put("to", Date.valueOf(to.atDay(1)));
        params.put("project", project);
        params.put("resourceType", resourceType);
        return mapper.trendByMonth(params).stream()
                .map(row -> new CostTrendPoint(
                        String.valueOf(row.get("month")),
                        Money.of(toBigDecimal(row.get("total")))))
                .toList();
    }

    private static String dimension(Object value) {
        if (value == null) return null;
        String s = value.toString();
        return ALL.equals(s) ? null : s;
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal bd) return bd;
        if (value instanceof Number n) return new BigDecimal(n.toString());
        return new BigDecimal(String.valueOf(value));
    }
}
