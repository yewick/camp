package com.camp.resource.application.service;

import com.camp.shared.event.TicketApprovedEvent;
import com.camp.shared.port.ResourceLifecyclePort;
import com.camp.shared.port.TicketType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 工单审批通过 → 资源状态联动：
 * 释放/续费类工单审批通过时资源流转到 PENDING_CONFIRM（待工单执行释放或顺延）；
 * 申请/开通类工单的资源此时尚未存在或刚开通，不做状态流转。
 */
@Component
public class TicketApprovedListener {

    private static final Logger log = LoggerFactory.getLogger(TicketApprovedListener.class);

    private final ResourceLifecyclePort resourceLifecyclePort;

    public TicketApprovedListener(ResourceLifecyclePort resourceLifecyclePort) {
        this.resourceLifecyclePort = resourceLifecyclePort;
    }

    @EventListener
    public void onTicketApproved(TicketApprovedEvent event) {
        if (event.type() == TicketType.RENEW || event.type() == TicketType.RELEASE) {
            boolean changed = resourceLifecyclePort.markPendingConfirm(event.resourceId());
            log.info("[修改] 工单审批通过联动资源状态 ticketId={} type={} resourceId={} 流转={}",
                    event.ticketId(), event.type(), event.resourceId(), changed);
        } else {
            log.debug("[修改] 工单审批通过 ticketId={} type={} resourceId={} 无需资源状态联动",
                    event.ticketId(), event.type(), event.resourceId());
        }
    }
}
