package com.camp.idle.domain.model;

import java.time.LocalDate;

/** 单日监控指标快照。 */
public record DailyMetric(LocalDate date, double avgCpuPercent, int avgConnections) {
}
