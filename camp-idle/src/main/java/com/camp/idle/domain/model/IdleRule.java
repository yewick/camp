package com.camp.idle.domain.model;

import com.camp.shared.port.ResourceType;

import java.util.Objects;

/**
 * 闲置判定规则聚合：连续 N 天 CPU 平均值与连接数均低于阈值即判空闲。
 * 规则持久化在配置表中，修改后下一次判定即生效；resourceType 为空表示适用全部资源类型。
 */
public class IdleRule {

    private Long id;
    private String name;
    private ResourceType resourceType;
    private int consecutiveDays;
    private double cpuThresholdPercent;
    private int connectionThreshold;
    private boolean enabled;

    public IdleRule(Long id, String name, ResourceType resourceType, int consecutiveDays,
                    double cpuThresholdPercent, int connectionThreshold, boolean enabled) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name 不能为空");
        validateThresholds(consecutiveDays, cpuThresholdPercent, connectionThreshold);
        this.id = id;
        this.name = name;
        this.resourceType = resourceType;
        this.consecutiveDays = consecutiveDays;
        this.cpuThresholdPercent = cpuThresholdPercent;
        this.connectionThreshold = connectionThreshold;
        this.enabled = enabled;
    }

    /** 仅阈值构造（规则引擎判定场景）。 */
    public IdleRule(int consecutiveDays, double cpuThresholdPercent, int connectionThreshold) {
        validateThresholds(consecutiveDays, cpuThresholdPercent, connectionThreshold);
        this.name = "default";
        this.consecutiveDays = consecutiveDays;
        this.cpuThresholdPercent = cpuThresholdPercent;
        this.connectionThreshold = connectionThreshold;
        this.enabled = true;
    }

    private static void validateThresholds(int consecutiveDays, double cpuThresholdPercent, int connectionThreshold) {
        if (consecutiveDays <= 0) throw new IllegalArgumentException("consecutiveDays 必须 > 0");
        if (cpuThresholdPercent < 0 || cpuThresholdPercent > 100)
            throw new IllegalArgumentException("cpuThresholdPercent 必须在 0-100 之间");
        if (connectionThreshold < 0) throw new IllegalArgumentException("connectionThreshold 必须 >= 0");
    }

    /** 修改规则内容（阈值热改，下一次判定即生效）。 */
    public void update(String name, ResourceType resourceType, int consecutiveDays,
                       double cpuThresholdPercent, int connectionThreshold) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name 不能为空");
        validateThresholds(consecutiveDays, cpuThresholdPercent, connectionThreshold);
        this.name = name;
        this.resourceType = resourceType;
        this.consecutiveDays = consecutiveDays;
        this.cpuThresholdPercent = cpuThresholdPercent;
        this.connectionThreshold = connectionThreshold;
    }

    public void enable() { this.enabled = true; }

    public void disable() { this.enabled = false; }

    /** 规则是否适用于该资源类型（null 适用全部）。 */
    public boolean appliesTo(ResourceType type) {
        return resourceType == null || resourceType == type;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public ResourceType getResourceType() { return resourceType; }
    public int getConsecutiveDays() { return consecutiveDays; }
    public double getCpuThresholdPercent() { return cpuThresholdPercent; }
    public int getConnectionThreshold() { return connectionThreshold; }
    public boolean isEnabled() { return enabled; }

    @Override
    public boolean equals(Object o) {
        return o instanceof IdleRule r && id != null && Objects.equals(id, r.id);
    }

    @Override
    public int hashCode() { return Objects.hashCode(id); }
}
