package com.camp.idle.domain.service;

import com.camp.idle.domain.model.DailyMetric;
import com.camp.idle.domain.model.IdleRule;

import java.util.Comparator;
import java.util.List;

/**
 * 闲置判定规则引擎：取最近 N 天指标，全部满足 CPU 与连接数阈值则判定闲置。
 * 指标不足 N 天时保守地不判闲置，避免新资源被误杀。
 */
public class IdleDetectionService {

    public boolean isIdle(IdleRule rule, List<DailyMetric> metrics) {
        List<DailyMetric> recent = metrics.stream()
                .sorted(Comparator.comparing(DailyMetric::date).reversed())
                .limit(rule.getConsecutiveDays())
                .toList();
        if (recent.size() < rule.getConsecutiveDays()) {
            return false;
        }
        return recent.stream().allMatch(m ->
                m.avgCpuPercent() < rule.getCpuThresholdPercent()
                        && m.avgConnections() < rule.getConnectionThreshold());
    }
}
