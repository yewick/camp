package com.camp.notification.application.service;

import com.camp.notification.domain.model.NotifyMessage;
import com.camp.notification.domain.model.NotifyTemplate;
import com.camp.shared.port.NotifyPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 通知应用服务：按模板编码渲染并发送（骨架，渠道发送先落内存日志）。 */
@Service
public class NotificationAppService implements NotifyPort {

    private static final Logger log = LoggerFactory.getLogger(NotificationAppService.class);

    /** 内置模板示例；M3 迁移至 notify_template 表。 */
    private static final Map<String, NotifyTemplate> TEMPLATES = new ConcurrentHashMap<>(Map.of(
            "IDLE_WARNING", new NotifyTemplate("IDLE_WARNING", "疑似闲置资源预警",
                    "资源 {resourceName}（{accountId}）连续 {days} 天 CPU/连接数低于阈值，请确认是否仍在使用。"),
            "BUDGET_EXCEEDED", new NotifyTemplate("BUDGET_EXCEEDED", "预算超支预警",
                    "项目 {project} 在 {month} 的费用 {actual} 已超过预算 {budget}。"),
            "RESOURCE_EXPIRING", new NotifyTemplate("RESOURCE_EXPIRING", "云资源即将到期",
                    "资源 {resourceName}（{accountId}）将于 {expireDate} 到期，请及时续费或释放。")
    ));

    @Override
    public void send(String templateCode, String receiver, Map<String, String> variables) {
        NotifyTemplate template = TEMPLATES.get(templateCode);
        if (template == null) {
            log.warn("[异常] 未知通知模板 templateCode={} receiver={}", templateCode, receiver);
            throw new IllegalArgumentException("未知通知模板: " + templateCode);
        }
        NotifyMessage message = new NotifyMessage(templateCode, receiver, template.title(),
                template.renderBody(variables), Instant.now());
        // TODO M3: 接入站内信/邮件/Webhook 渠道并落库
        log.info("[通知] 发送 templateCode={} receiver={} title={}", templateCode, message.receiver(), message.title());
        log.debug("[通知] 消息内容: {}", message.content());
    }
}
