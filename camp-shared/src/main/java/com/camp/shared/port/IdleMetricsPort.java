package com.camp.shared.port;

import java.time.LocalDate;
import java.util.List;

/** 资源监控指标出站端口：拉取单个资源最近若干天的日监控指标。真实实现对接监控系统，本期由 Mock 适配器提供。 */
public interface IdleMetricsPort {

    /** 返回最近 days 天的指标快照（按日期升序），数据不足时返回已有的天数。 */
    List<DailyMetricSnapshot> fetchMetrics(String accountId, String providerResourceId, int days);

    record DailyMetricSnapshot(LocalDate date, double avgCpuPercent, int avgConnections) {
    }
}
