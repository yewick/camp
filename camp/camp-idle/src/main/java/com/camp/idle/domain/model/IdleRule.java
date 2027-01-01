package com.camp.idle.domain.model;

/**
 * 闲置判定规则（可配置阈值）：连续 N 天 CPU 平均值与连接数均低于阈值即判空闲。
 * 规则持久化在配置表中，修改后下一次判定即生效。
 */
public record IdleRule(int consecutiveDays, double cpuThresholdPercent, int connectionThreshold) {

    public IdleRule {
        if (consecutiveDays <= 0) throw new IllegalArgumentException("consecutiveDays 必须 > 0");
        if (cpuThresholdPercent < 0 || cpuThresholdPercent > 100)
            throw new IllegalArgumentException("cpuThresholdPercent 必须在 0-100 之间");
        if (connectionThreshold < 0) throw new IllegalArgumentException("connectionThreshold 必须 >= 0");
    }
}
