package com.camp.cost.domain.repository;

import com.camp.cost.domain.model.Budget;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/** 预算仓储出站端口。 */
public interface BudgetRepository {

    /** 全部预算，按 month、project 排序。 */
    List<Budget> findAll();

    Optional<Budget> findById(Long id);

    Optional<Budget> findByProjectAndMonth(String project, YearMonth month);

    /** 某月全部预算。 */
    List<Budget> findByMonth(YearMonth month);

    /** id 为空时插入并回填主键（返回带 id 的新实例），否则整行更新并返回原实例。 */
    Budget save(Budget budget);

    void delete(Long id);
}
