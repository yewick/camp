package com.camp.ticket.domain.model;

import com.camp.shared.port.TicketType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 工单详情时间线节点：申请（APPLYING，无前置流水）→ 审批 → 开通 → 续费 → 释放。
 * stage/result 为人可读的阶段与结果（如 “审批”/“通过”、“开通”/“开通完成”）。
 */
public record TimelineNode(String stage, String result, String fromStatus, String toStatus,
                           String operator, String comment, Instant at, String externalRef) {

    public static final String STAGE_APPLY = "申请";
    public static final String STAGE_APPROVE = "审批";
    public static final String STAGE_PROVISION = "开通";
    public static final String STAGE_RENEW = "续费";
    public static final String STAGE_RELEASE = "释放";

    /** 由工单聚合推导时间线：申请节点在前，流水按发生顺序追加。 */
    public static List<TimelineNode> of(LifecycleTicket ticket) {
        List<TimelineNode> nodes = new ArrayList<>();
        nodes.add(new TimelineNode(STAGE_APPLY, "已提交", null, TicketStatus.APPLYING.name(),
                ticket.getApplicant(), ticket.getReason(), ticket.getCreatedAt(), null));
        for (TicketAction action : ticket.getActions()) {
            nodes.add(new TimelineNode(stageOf(ticket.getType(), action), resultOf(action), action.from().name(),
                    action.to().name(), action.operator(), action.comment(), action.at(), action.externalRef()));
        }
        return List.copyOf(nodes);
    }

    private static String stageOf(TicketType type, TicketAction action) {
        if (action.to() == TicketStatus.APPROVED || action.to() == TicketStatus.REJECTED) {
            return STAGE_APPROVE;
        }
        if (action.to() == TicketStatus.PROVISIONED) {
            return STAGE_PROVISION;
        }
        if (action.to() == TicketStatus.RELEASED) {
            return STAGE_RELEASE;
        }
        return Objects.requireNonNullElse(type, TicketType.APPLY) == TicketType.RENEW ? STAGE_RENEW : STAGE_PROVISION;
    }

    private static String resultOf(TicketAction action) {
        return switch (action.to()) {
            case APPROVED -> "通过";
            case REJECTED -> "驳回";
            case PROVISIONED -> "开通完成";
            case RENEWED -> "续费完成";
            case RELEASED -> "释放完成";
            case APPLYING -> "申请中";
        };
    }
}
