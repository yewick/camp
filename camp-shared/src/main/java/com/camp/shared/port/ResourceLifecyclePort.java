package com.camp.shared.port;

/**
 * 跨上下文端口：camp-ticket 通过本端口读取台账并推进资源状态，实现位于 camp-resource。
 * 资源在台账中的定位统一用 resourceId（云侧 providerResourceId，如 i-0a1b2c3d）。
 */
public interface ResourceLifecyclePort {

    /**
     * 审批通过 → 资源流转到待确认（RUNNING/SUSPECTED_IDLE → PENDING_CONFIRM）。
     *
     * @return 是否发生状态流转；已处于 PENDING_CONFIRM、已释放或台账中不存在时返回 false（幂等）
     */
    boolean markPendingConfirm(String providerResourceId);

    /**
     * 工单执行完成 → 资源置为已释放（任意非 RELEASED 状态 → RELEASED）。
     *
     * @return 是否发生状态流转；已释放或台账中不存在时返回 false（幂等）
     */
    boolean markReleased(String providerResourceId);

    /**
     * 续费执行完成 → 到期日顺延（原到期日距今不足一年时延至今天起 12 个月，否则在原到期日基础上顺延 12 个月），不改变状态。
     *
     * @return 是否续费成功；资源不存在或已释放时返回 false
     */
    boolean extendExpire(String providerResourceId);
}
