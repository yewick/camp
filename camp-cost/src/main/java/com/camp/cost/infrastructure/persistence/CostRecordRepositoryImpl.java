package com.camp.cost.infrastructure.persistence;

import com.camp.cost.domain.model.CostRecord;
import com.camp.cost.domain.repository.CostRecordRepository;
import com.camp.shared.model.Money;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** MyBatis 仓储适配器：cost_record 表。billing_month 列 DATE 存当月 1 日。 */
@Repository
public class CostRecordRepositoryImpl implements CostRecordRepository {

    private final CostRecordMapper mapper;

    public CostRecordRepositoryImpl(CostRecordMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * 先删后插。不加 @Transactional：事务由调用方（CostImportAppService 的 TransactionTemplate）控制。
     */
    @Override
    public void replaceByMonth(YearMonth month, List<CostRecord> records) {
        String monthParam = month.atDay(1).toString();
        mapper.deleteByMonth(monthParam);
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Map<String, Object>> rows = records.stream().map(r -> {
            Map<String, Object> row = new HashMap<>();
            row.put("project", r.project());
            row.put("department", r.department());
            row.put("resourceType", r.resourceType());
            row.put("billingMonth", Date.valueOf(r.billingMonth().atDay(1)));
            row.put("amount", r.amount().amount());
            return row;
        }).toList();
        mapper.batchInsert(rows);
    }

    @Override
    public Map<String, Money> sumByProject(YearMonth month) {
        Map<String, Money> result = new LinkedHashMap<>();
        for (Map<String, Object> row : mapper.sumByProject(month.atDay(1).toString())) {
            result.put((String) row.get("project"), Money.of(new BigDecimal(row.get("total").toString())));
        }
        return result;
    }

    @Override
    public List<CostRecord> findByMonth(YearMonth month) {
        return mapper.selectByMonth(month.atDay(1).toString()).stream()
                .map(row -> new CostRecord(
                        ((Number) row.get("id")).longValue(),
                        (String) row.get("project"),
                        (String) row.get("department"),
                        (String) row.get("resource_type"),
                        toYearMonth(row.get("billing_month")),
                        Money.of(new BigDecimal(row.get("amount").toString()))))
                .toList();
    }

    private YearMonth toYearMonth(Object value) {
        if (value instanceof Date d) return YearMonth.from(d.toLocalDate());
        if (value instanceof LocalDate ld) return YearMonth.from(ld);
        if (value instanceof YearMonth ym) return ym;
        return YearMonth.parse(value.toString().substring(0, 7));
    }
}
