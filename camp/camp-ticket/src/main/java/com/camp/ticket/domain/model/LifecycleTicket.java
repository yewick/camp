package com.camp.ticket.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 生命周期工单聚合根：申请→审批→开通→续费/释放，流水完整记录全流程。 */
public class LifecycleTicket {

    private Long id;
    private final String applicant;
    private final String resourceId;
    private TicketStatus status;
    private final List<TicketAction> actions = new ArrayList<>();

    public LifecycleTicket(String applicant, String resourceId) {
        this.applicant = applicant;
        this.resourceId = resourceId;
        this.status = TicketStatus.APPLYING;
    }

    public void approve(String operator, String comment) {
        transit(TicketStatus.APPROVED, operator, comment);
    }

    public void reject(String operator, String comment) {
        transit(TicketStatus.REJECTED, operator, comment);
    }

    public void markProvisioned(String operator) {
        transit(TicketStatus.PROVISIONED, operator, "开通完成");
    }

    public void renew(String operator) {
        transit(TicketStatus.RENEWED, operator, "续费完成");
    }

    public void release(String operator, String comment) {
        transit(TicketStatus.RELEASED, operator, comment);
    }

    private void transit(TicketStatus target, String operator, String comment) {
        if (!status.canTransitTo(target)) {
            throw new IllegalStateException("工单 " + id + " 不允许从 " + status + " 转移到 " + target);
        }
        actions.add(new TicketAction(status, target, operator, comment, Instant.now()));
        this.status = target;
    }

    /** 从持久化数据重建状态，不触发状态机校验与流水记录。 */
    public void restoreStatus(TicketStatus status) { this.status = status; }

    /** 从持久化数据重建历史流水。 */
    public void restoreAction(TicketAction action) { this.actions.add(action); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getApplicant() { return applicant; }
    public String getResourceId() { return resourceId; }
    public TicketStatus getStatus() { return status; }
    public List<TicketAction> getActions() { return Collections.unmodifiableList(actions); }
}
