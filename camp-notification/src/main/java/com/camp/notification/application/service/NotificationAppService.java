package com.camp.notification.application.service;

import com.camp.notification.application.port.MessageChannelPort;
import com.camp.notification.domain.model.NotifyMessage;
import com.camp.notification.domain.model.NotifyTemplate;
import com.camp.notification.domain.repository.NotifyTemplateRepository;
import com.camp.shared.port.NotifyPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 通知应用服务：从 notify_template 表读取模板渲染，按接收人选择渠道投递。
 * 渠道规则：默认走站内信（IN_APP 落库）；接收人看起来是邮箱（含 @）时额外走邮件（MAIL Mock）。
 */
@Service
public class NotificationAppService implements NotifyPort {

    private static final Logger log = LoggerFactory.getLogger(NotificationAppService.class);
    private static final String CHANNEL_IN_APP = "IN_APP";
    private static final String CHANNEL_MAIL = "MAIL";

    private final NotifyTemplateRepository templateRepository;
    private final Map<String, MessageChannelPort> channels;

    public NotificationAppService(NotifyTemplateRepository templateRepository, List<MessageChannelPort> channels) {
        this.templateRepository = templateRepository;
        this.channels = channels.stream()
                .collect(Collectors.toMap(MessageChannelPort::channel, c -> c));
    }

    @Override
    public void send(String templateCode, String receiver, Map<String, String> variables) {
        send(templateCode, receiver, variables, null);
    }

    /** 带业务关联键发送：refKey 随通知落库，供按业务对象查询最近一次发送时间（去重）。 */
    public void send(String templateCode, String receiver, Map<String, String> variables, String refKey) {
        NotifyTemplate template = templateRepository.findByCode(templateCode).orElse(null);
        if (template == null) {
            log.warn("[异常] 未知通知模板 templateCode={} receiver={}", templateCode, receiver);
            throw new IllegalArgumentException("未知通知模板: " + templateCode);
        }
        String content = template.renderBody(variables);
        String safeReceiver = receiver == null || receiver.isBlank() ? "unknown" : receiver;
        boolean isMail = safeReceiver.contains("@");
        deliver(templateCode, safeReceiver, template.title(), content, isMail ? CHANNEL_MAIL : CHANNEL_IN_APP, refKey);
        if (isMail) {
            deliver(templateCode, safeReceiver, template.title(), content, CHANNEL_IN_APP, refKey);
        }
    }

    private void deliver(String templateCode, String receiver, String title, String content,
                         String channel, String refKey) {
        MessageChannelPort port = channels.get(channel);
        if (port == null) {
            log.warn("[异常] 未配置通知渠道 channel={} templateCode={}", channel, templateCode);
            return;
        }
        NotifyMessage message = new NotifyMessage(templateCode, receiver, title, content, channel, refKey,
                Instant.now());
        port.deliver(message);
        log.info("[通知] 发送 templateCode={} receiver={} channel={} refKey={} title={}",
                templateCode, receiver, channel, refKey, title);
        log.debug("[通知] 消息内容: {}", content);
    }
}
