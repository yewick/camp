package com.camp.ticket.domain.model;

import com.camp.shared.port.TicketType;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 生命周期工单聚合根：申请→审批→开通→续费/释放，流水完整记录全流程。
 * 申请节点以 APPLYING 状态落库，时间线由 {@code createdAt} + {@link TicketAction} 流水组成：
 * 申请（createdAt）→ 审批 → 开通 → 续费 → 释放 全部节点。
 */
public class LifecycleTicket {

    private static final String SYSTEM_OPERATOR = "system";

    /** 幂等缓存反序列化工厂：直接从 JSON 字段重建聚合（含落库时间与流水），不触发状态机校验。 */
    @JsonCreator
    static LifecycleTicket fromCache(@JsonProperty("id") Long id,
                                     @JsonProperty("type") TicketType type,
                                     @JsonProperty("applicant") String applicant,
                                     @JsonProperty("resourceId") String resourceId,
                                     @JsonProperty("reason") String reason,
                                     @JsonProperty("status") TicketStatus status,
                                     @JsonProperty("createdAt") Instant createdAt,
                                     @JsonProperty("actions") List<TicketAction> actions,
                                     @JsonProperty("persistedActionCount") Integer persistedActionCount) {
        LifecycleTicket ticket = new LifecycleTicket(type, applicant, resourceId, reason);
        ticket.id = id;
        ticket.status = status;
        ticket.createdAt = createdAt;
        if (actions != null) {
            ticket.actions.addAll(actions);
        }
        ticket.persistedActionCount = persistedActionCount != null ? persistedActionCount : ticket.actions.size();
        return ticket;
    }

    private Long id;
    private final TicketType type;
    private final String applicant;
    private final String resourceId;
    private String reason;
    private TicketStatus status;
    private Instant createdAt;
    private final List<TicketAction> actions = new ArrayList<>();
    /** 已落库的流水条数（重建时设置）；新追加的流水 at 为 null，由仓储落库后回填时间并推进该计数。 */
    private int persistedActionCount;

    public LifecycleTicket(TicketType type, String applicant, String resourceId, String reason) {
        if (type == null) {
            throw new IllegalArgumentException("工单类型不能为空");
        }
        if (isBlank(applicant)) {
            throw new IllegalArgumentException("申请人不能为空");
        }
        if (isBlank(resourceId)) {
            throw new IllegalArgumentException("资源标识不能为空");
        }
        this.type = type;
        this.applicant = applicant;
        this.resourceId = resourceId;
        this.reason = reason;
        this.status = TicketStatus.APPLYING;
        this.createdAt = Instant.now();
    }

    /** 兼容骨架：默认按“申请”类型创建。 */
    public LifecycleTicket(String applicant, String resourceId) {
        this(TicketType.APPLY, applicant, resourceId, null);
    }

    public void update(String reason, TicketType type) {
        requireStatus(TicketStatus.APPLYING, "只有申请中的工单可以修改");
        if (type != null) {
            throw new IllegalArgumentException("工单类型创建后不可修改");
        }
        if (reason != null) {
            this.reason = reason;
        }
    }

    public void approve(String operator, String comment) {
        transit(TicketStatus.APPROVED, operator, comment, null);
    }

    public void reject(String operator, String comment) {
        transit(TicketStatus.REJECTED, operator, comment, null);
    }

    /** 审批通过后的执行校验：当前状态是否允许执行该类型工单对应的云侧动作（纯校验，不记录流水）。 */
    public void requireExecutable() {
        TicketStatus target = targetOf(type);
        if (!status.canTransitTo(target)) {
            throw new IllegalStateException("工单 " + id + "（" + type + "）不允许从 " + status + " 转移到 " + target);
        }
    }

    /** 执行工单：按类型流转到 开通成功 / 续费完成 / 释放完成，并把云侧执行回执写入流水。 */
    public void complete(String externalRef) {
        String comment = switch (type) {
            case APPLY, PROVISION -> "开通完成 " + externalRef;
            case RENEW -> "续费完成 " + externalRef;
            case RELEASE -> "释放完成 " + externalRef;
        };
        transit(targetOf(type), SYSTEM_OPERATOR, comment, externalRef);
    }

    /** 直接流转到释放（兼容旧方法）：续费/释放类工单执行释放动作。 */
    public void markProvisioned(String operator) {
        transit(TicketStatus.PROVISIONED, operator, "开通完成", null);
    }

    public void renew(String operator) {
        transit(TicketStatus.RENEWED, operator, "续费完成", null);
    }

    public void release(String operator, String comment) {
        transit(TicketStatus.RELEASED, operator, comment, null);
    }

    private static TicketStatus targetOf(TicketType type) {
        return switch (type) {
            case APPLY, PROVISION -> TicketStatus.PROVISIONED;
            case RENEW -> TicketStatus.RENEWED;
            case RELEASE -> TicketStatus.RELEASED;
        };
    }

    private void requireStatus(TicketStatus expected, String message) {
        if (status != expected) {
            throw new IllegalStateException("工单 " + id + " 当前状态 " + status + "，" + message);
        }
    }

    private void transit(TicketStatus target, String operator, String comment, String externalRef) {
        if (!status.canTransitTo(target)) {
            throw new IllegalStateException("工单 " + id + " 不允许从 " + status + " 转移到 " + target);
        }
        actions.add(new TicketAction(status, target, operator, comment, null, externalRef));
        this.status = target;
    }

    /** 从持久化数据重建状态，不触发状态机校验与流水记录。 */
    @JsonIgnore
    public void restoreStatus(TicketStatus status) { this.status = status; }

    /** 从持久化数据重建创建时间。 */
    @JsonIgnore
    public void restoreCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    /** 从持久化数据重建历史流水（带落库时间）。 */
    @JsonIgnore
    public void restoreAction(TicketAction action) {
        this.actions.add(action);
        this.persistedActionCount = this.actions.size();
    }

    /** 自上次落库以来新增、尚未持久化的流水。 */
    public List<TicketAction> pendingActions() {
        return List.copyOf(actions.subList(persistedActionCount, actions.size()));
    }

    /** 仓储落库成功后回填时间并推进已持久化计数。 */
    public void markActionsPersisted(int count) {
        for (int i = 0; i < count; i++) {
            int idx = persistedActionCount + i;
            TicketAction a = actions.get(idx);
            actions.set(idx, new TicketAction(a.from(), a.to(), a.operator(), a.comment(), Instant.now(), a.externalRef()));
        }
        persistedActionCount += count;
    }

    @JsonIgnore
    public int getPersistedActionCount() { return persistedActionCount; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public TicketType getType() { return type; }
    public String getApplicant() { return applicant; }
    public String getResourceId() { return resourceId; }
    public String getReason() { return reason; }
    public TicketStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public List<TicketAction> getActions() { return Collections.unmodifiableList(actions); }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
