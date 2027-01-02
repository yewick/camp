package com.camp.shared.port;

import com.camp.shared.model.Money;

import java.util.List;

/**
 * 云账单出站端口：按账期返回各资源月费账单行（已按 project × resourceType 聚合）。
 * 本期由 camp-bootstrap 的 Mock 适配器基于台账资源月费生成。
 */
public interface BillingPort {

    /**
     * 拉取某账期的月度账单。
     *
     * @param billingMonth yyyy-MM
     */
    List<BillLine> fetchMonthlyBills(String billingMonth);

    /** 账单行：某项目某资源类型当月的费用合计；project 必有值（未归属资源归入“未分配”）。 */
    record BillLine(String project, String department, ResourceType resourceType, Money amount) {
    }
}
