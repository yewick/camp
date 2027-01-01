package com.camp.idle.domain.model;

import java.time.LocalDate;

/** 闲置判定记录聚合：保留判定时间、命中规则、指标快照，可追溯。 */
public record IdleRecord(
        Long id,
        String accountId,
        String providerResourceId,
        IdleRule matchedRule,
        LocalDate detectedOn
) {
}
