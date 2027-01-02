package com.camp.cost.domain.repository;

import com.camp.cost.domain.model.CostRecord;
import com.camp.shared.model.Money;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/** 成本记录仓储出站端口。 */
public interface CostRecordRepository {

    /** 用新账单整月覆盖旧记录（同月重复导入幂等）。调用方负责事务边界，实现内部先删后插。 */
    void replaceByMonth(YearMonth month, List<CostRecord> records);

    /** 某月各项目成本合计；无记录的项目不在结果中。 */
    Map<String, Money> sumByProject(YearMonth month);

    /** 某月全部记录。 */
    List<CostRecord> findByMonth(YearMonth month);
}
