package com.camp.resource.domain.model;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 资源状态机：运行中 → 疑似闲置 → 待确认 → 已释放，允许恢复与再判定。
 * 非法转移由 {@link #canTransitTo(ResourceStatus)} 拒绝。
 */
public enum ResourceStatus {

    RUNNING,
    SUSPECTED_IDLE,
    PENDING_CONFIRM,
    RELEASED;

    private static final Map<ResourceStatus, Set<ResourceStatus>> TRANSITIONS = new EnumMap<>(ResourceStatus.class);

    static {
        TRANSITIONS.put(RUNNING, EnumSet.of(SUSPECTED_IDLE, RELEASED));
        TRANSITIONS.put(SUSPECTED_IDLE, EnumSet.of(RUNNING, PENDING_CONFIRM, SUSPECTED_IDLE, RELEASED));
        TRANSITIONS.put(PENDING_CONFIRM, EnumSet.of(RUNNING, RELEASED));
        TRANSITIONS.put(RELEASED, EnumSet.noneOf(ResourceStatus.class));
    }

    public boolean canTransitTo(ResourceStatus target) {
        return TRANSITIONS.get(this).contains(target);
    }
}
