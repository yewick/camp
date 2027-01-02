package com.camp.bootstrap.adapter;

import com.camp.shared.port.IdleMetricsPort;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * 闲置监控指标的 Mock 适配器：按 providerResourceId 返回确定性的演示数据。
 * 低负载集合对应 MockCloudProviderAdapter 数据集中的 finance-slb / settlement-reports，
 * 连续低 CPU、低连接数，用于演示闲置命中的全链路；其余资源负载正常。
 */
@Component
public class MockIdleMetricsAdapter implements IdleMetricsPort {

    private static final double[] DEFAULT_LOAD = {20.0, 50};
    private static final Map<String, double[]> LOAD_BY_ID = Map.of(
            "i-0a1b2c3d", new double[]{32.5, 180},
            "rm-0x9y8z7", new double[]{18.0, 120},
            "lb-0k2j1h", new double[]{1.2, 3},
            "oss-fin-01", new double[]{0.5, 1});

    @Override
    public List<DailyMetricSnapshot> fetchMetrics(String accountId, String providerResourceId, int days) {
        double[] load = LOAD_BY_ID.getOrDefault(providerResourceId, DEFAULT_LOAD);
        LocalDate today = LocalDate.now();
        // 只返回已结算的最近 days 天（不含今天），按日期升序
        return IntStream.rangeClosed(1, Math.max(days, 0))
                .mapToObj(i -> {
                    LocalDate date = today.minusDays(i);
                    double cpu = dayValue(load[0], date);
                    int conn = (int) Math.max(0, Math.round(dayValue(load[1], date)));
                    return new DailyMetricSnapshot(date, cpu, conn);
                })
                .sorted(Comparator.comparing(DailyMetricSnapshot::date))
                .toList();
    }

    /** 以日期为种子做 ±20% 的确定性扰动，保证重复调用结果一致。 */
    private double dayValue(double base, LocalDate date) {
        double factor = 0.8 + 0.4 * Math.abs((date.toEpochDay() * 31 + 7) % 100) / 100.0;
        return base * factor;
    }
}
