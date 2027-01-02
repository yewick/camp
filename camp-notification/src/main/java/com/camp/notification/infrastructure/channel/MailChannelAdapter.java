package com.camp.notification.infrastructure.channel;

import com.camp.notification.application.port.MessageChannelPort;
import com.camp.notification.domain.model.NotifyMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 邮件渠道（Mock）：不真正发信，只记录发送日志。 */
@Component
public class MailChannelAdapter implements MessageChannelPort {

    public static final String CHANNEL = "MAIL";
    private static final Logger log = LoggerFactory.getLogger(MailChannelAdapter.class);

    @Override
    public String channel() {
        return CHANNEL;
    }

    @Override
    public void deliver(NotifyMessage message) {
        log.info("[通知] 邮件已发送(Mock) templateCode={} receiver={} title={}",
                message.templateCode(), message.receiver(), message.title());
    }
}
