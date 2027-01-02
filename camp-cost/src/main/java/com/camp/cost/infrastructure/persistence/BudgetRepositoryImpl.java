package com.camp.cost.infrastructure.persistence;

import com.camp.cost.domain.model.Budget;
import com.camp.cost.domain.repository.BudgetRepository;
import com.camp.shared.model.Money;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** MyBatis 仓储适配器：budget 表。month 列 DATE 存当月 1 日。 */
@Repository
public class BudgetRepositoryImpl implements BudgetRepository {

    private final BudgetMapper mapper;

    public BudgetRepositoryImpl(BudgetMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<Budget> findAll() {
        return mapper.selectAll().stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Budget> findById(Long id) {
        return Optional.ofNullable(mapper.selectById(id)).map(this::toDomain);
    }

    @Override
    public Optional<Budget> findByProjectAndMonth(String project, YearMonth month) {
        return Optional.ofNullable(mapper.selectByProjectAndMonth(params(null, project, month, null)))
                .map(this::toDomain);
    }

    @Override
    public List<Budget> findByMonth(YearMonth month) {
        return mapper.selectByMonth(month.atDay(1).toString()).stream().map(this::toDomain).toList();
    }

    @Override
    public Budget save(Budget budget) {
        Map<String, Object> params = params(budget.id(), budget.project(), budget.month(), budget.limit());
        if (budget.id() == null) {
            mapper.insert(params);
            Long id = ((Number) params.get("id")).longValue();
            return new Budget(id, budget.project(), budget.month(), budget.limit());
        }
        mapper.update(params);
        return budget;
    }

    @Override
    public void delete(Long id) {
        mapper.deleteById(id);
    }

    private Map<String, Object> params(Long id, String project, YearMonth month, Money amount) {
        Map<String, Object> params = new HashMap<>();
        params.put("id", id);
        params.put("project", project);
        params.put("month", month == null ? null : Date.valueOf(month.atDay(1)));
        params.put("amount", amount == null ? null : amount.amount());
        return params;
    }

    private Budget toDomain(Map<String, Object> row) {
        return new Budget(
                ((Number) row.get("id")).longValue(),
                (String) row.get("project"),
                toYearMonth(row.get("month")),
                Money.of(new BigDecimal(row.get("amount").toString())));
    }

    /** MyBatis 对 DATE 列返回 java.sql.Date（或 JDBC 4.2 的 LocalDate），统一转 YearMonth。 */
    private YearMonth toYearMonth(Object value) {
        if (value instanceof java.sql.Date d) return YearMonth.from(d.toLocalDate());
        if (value instanceof LocalDate ld) return YearMonth.from(ld);
        if (value instanceof YearMonth ym) return ym;
        return YearMonth.parse(value.toString().substring(0, 7));
    }
}
