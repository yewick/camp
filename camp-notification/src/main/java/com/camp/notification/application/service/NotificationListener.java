package com.camp.notification.application.service;

import com.camp.notification.domain.repository.NotifyMessageRepository;
import com.camp.notification.domain.service.IdleWarningPolicy;
import com.camp.shared.event.BudgetExceededEvent;
import com.camp.shared.event.IdleDetectedEvent;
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

    @EventListener
    public void onBudgetExceeded(BudgetExceededEvent event) {
        Map<String, String> vars = new HashMap<>();
        vars.put("project", event.project());
        vars.put("month", event.month());
        vars.put("actual", event.actual() == null ? "" : event.actual().amount().toPlainString());
        vars.put("budget", event.budget() == null ? "" : event.budget().amount().toPlainString());
        notificationAppService.send("BUDGET_EXCEEDED", event.receiver(), vars, event.project() + ":" + event.month());
        log.debug("[通知] 超支预警已发送 project={} month={}", event.project(), event.month());
    }
}
