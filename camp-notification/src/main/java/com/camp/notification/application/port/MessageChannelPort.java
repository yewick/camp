package com.camp.notification.application.port;

import com.camp.notification.domain.model.NotifyMessage;

/** 发送渠道端口：站内信、邮件等各自实现，由 NotificationAppService 按渠道名选择投递。 */
public interface MessageChannelPort {

    /** 渠道编码，如 IN_APP / MAIL。 */
    String channel();

    void deliver(NotifyMessage message);
}
