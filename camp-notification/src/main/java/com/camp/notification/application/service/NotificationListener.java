package com.camp.notification.application.service;

import com.camp.notification.domain.repository.NotifyMessageRepository;
import com.camp.notification.domain.service.IdleWarningPolicy;
import com.camp.shared.event.BudgetExceededEvent;
import com.camp.shared.event.IdleDetectedEvent;
import com.camp.shared.event.TicketApprovedEvent;
import com.camp.shared.event.TicketStatusChangedEvent;
import com.camp.shared.port.TicketType;
import com.camp.shared.port.NotifyPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * 领域事件监听：闲置预警 / 超支预警 → 渲染模板并发送。
 * 闲置预警按 {@link IdleWarningPolicy} 去重：新进入疑似闲置立即提醒，持续闲置不重复，
 * 超过 recheckDays 天未处理复催一次（camp.notification.idle-recheck-days，<=0 表示不复催）。
 */
@Component
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);
    private static final String TEMPLATE_IDLE_WARNING = "IDLE_WARNING";
    private static final String TEMPLATE_BUDGET_EXCEEDED = "BUDGET_EXCEEDED";
    private static final String TEMPLATE_TICKET_APPROVED = "TICKET_APPROVED";
    private static final String TEMPLATE_TICKET_REJECTED = "TICKET_REJECTED";
    private static final String TEMPLATE_TICKET_EXECUTED = "TICKET_EXECUTED";

    private final NotificationAppService notificationAppService;
    private final NotifyMessageRepository messageRepository;
    private final IdleWarningPolicy idleWarningPolicy = new IdleWarningPolicy();
    private final int idleRecheckDays;

    public NotificationListener(NotificationAppService notificationAppService,
                                NotifyMessageRepository messageRepository,
                                @Value("${camp.notification.idle-recheck-days:7}") int idleRecheckDays) {
        this.notificationAppService = notificationAppService;
        this.messageRepository = messageRepository;
        this.idleRecheckDays = idleRecheckDays;
    }

    @EventListener
    public void onIdleDetected(IdleDetectedEvent event) {
        String refKey = event.accountId() + ":" + event.providerResourceId();
        String receiver = event.owner() == null || event.owner().isBlank() ? "unknown" : event.owner();
        Instant lastNotifiedAt = messageRepository
                .findLatestSentAt(TEMPLATE_IDLE_WARNING, receiver, refKey)
                .orElse(null);
        Instant now = Instant.now();
        if (!idleWarningPolicy.shouldNotify(event.newlyIdle(), lastNotifiedAt, now, idleRecheckDays)) {
            log.debug("[通知] 闲置预警去重跳过 providerId={} owner={} lastNotifiedAt={} recheckDays={}",
                    event.providerResourceId(), receiver, lastNotifiedAt, idleRecheckDays);
            return;
        }
        Map<String, String> vars = new HashMap<>();
        vars.put("resourceName", event.resourceName() == null ? event.providerResourceId() : event.resourceName());
        vars.put("accountId", event.accountId());
        vars.put("days", String.valueOf(event.consecutiveDays()));
        notificationAppService.send(TEMPLATE_IDLE_WARNING, receiver, vars, refKey);
        log.info("[通知] 闲置预警已发送 providerId={} owner={} newlyIdle={} recheck={}",
                event.providerResourceId(), receiver, event.newlyIdle(), !event.newlyIdle());
    }

    /**
     * 超支预警去重：同一项目同一账期只提醒一次（refKey = project:month），
     * 导入后定时复核或重复导入再次触发判定时不重复发送。
     */
    @EventListener
    public void onBudgetExceeded(BudgetExceededEvent event) {
        String refKey = event.project() + ":" + event.month();
        if (messageRepository.findLatestSentAt(TEMPLATE_BUDGET_EXCEEDED, event.receiver(), refKey).isPresent()) {
            log.debug("[通知] 超支预警已发送过，跳过 project={} month={} receiver={}",
                    event.project(), event.month(), event.receiver());
            return;
        }
        Map<String, String> vars = new HashMap<>();
        vars.put("project", event.project());
        vars.put("month", event.month());
        vars.put("actual", event.actual() == null ? "" : event.actual().amount().toPlainString());
        vars.put("budget", event.budget() == null ? "" : event.budget().amount().toPlainString());
        notificationAppService.send(TEMPLATE_BUDGET_EXCEEDED, event.receiver(), vars, refKey);
        log.info("[通知] 超支预警已发送 project={} month={} receiver={}", event.project(), event.month(), event.receiver());
    }

    /** 工单审批通过 → 通知申请人（refKey = ticketId:APPROVED，同一工单同一节点只发一次）。 */
    @EventListener
    public void onTicketApproved(TicketApprovedEvent event) {
        String refKey = event.ticketId() + ":APPROVED";
        if (messageRepository.findLatestSentAt(TEMPLATE_TICKET_APPROVED, event.applicant(), refKey).isPresent()) {
            log.debug("[通知] 工单审批通过通知已发送过，跳过 ticketId={}", event.ticketId());
            return;
        }
        Map<String, String> vars = ticketVars(event.ticketId(), event.type(), event.resourceId(), event.operator());
        vars.put("comment", event.comment() == null || event.comment().isBlank() ? "" : "意见：" + event.comment());
        notificationAppService.send(TEMPLATE_TICKET_APPROVED, event.applicant(), vars, refKey);
        log.info("[通知] 工单审批通过通知已发送 ticketId={} applicant={}", event.ticketId(), event.applicant());
    }

    /** 工单状态流转（驳回/开通/续费/释放）→ 通知申请人，每个节点只发一次。 */
    @EventListener
    public void onTicketStatusChanged(TicketStatusChangedEvent event) {
        boolean rejected = "REJECTED".equals(event.toStatus());
        String template = rejected ? TEMPLATE_TICKET_REJECTED : TEMPLATE_TICKET_EXECUTED;
        String refKey = event.ticketId() + ":" + event.toStatus();
        if (messageRepository.findLatestSentAt(template, event.applicant(), refKey).isPresent()) {
            log.debug("[通知] 工单状态通知已发送过，跳过 ticketId={} to={}", event.ticketId(), event.toStatus());
            return;
        }
        Map<String, String> vars = ticketVars(event.ticketId(), event.type(), event.resourceId(), event.operator());
        if (rejected) {
            vars.put("comment", event.comment() == null || event.comment().isBlank() ? "未填写" : event.comment());
        } else {
            vars.put("result", event.comment() == null || event.comment().isBlank() ? event.toStatus() : event.comment());
        }
        notificationAppService.send(template, event.applicant(), vars, refKey);
        log.info("[通知] 工单状态通知已发送 ticketId={} template={} applicant={}",
                event.ticketId(), template, event.applicant());
    }

    private Map<String, String> ticketVars(Long ticketId, TicketType type, String resourceId, String operator) {
        Map<String, String> vars = new HashMap<>();
        vars.put("ticketId", String.valueOf(ticketId));
        vars.put("type", type == null ? "" : type.name());
        vars.put("resourceId", resourceId == null ? "" : resourceId);
        vars.put("operator", operator == null || operator.isBlank() ? "system" : operator);
        return vars;
    }
}
