package com.camp.idle.domain.model;

import java.time.LocalDate;
import java.util.List;

/** 闲置判定记录聚合：保留判定时间、命中规则、指标快照，可追溯。 */
public record IdleRecord(
        Long id,
        Long ruleId,
        String ruleName,
        String accountId,
        String providerResourceId,
        String resourceName,
        IdleRule matchedRule,
        List<DailyMetric> metricsSnapshot,
        LocalDate detectedOn
) {
}
