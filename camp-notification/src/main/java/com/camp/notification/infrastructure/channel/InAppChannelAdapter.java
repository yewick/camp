package com.camp.notification.infrastructure.channel;

import com.camp.notification.application.port.MessageChannelPort;
import com.camp.notification.domain.model.NotifyMessage;
import com.camp.notification.domain.repository.NotifyMessageRepository;
import org.springframework.stereotype.Component;

/** 站内信渠道：通知落 notify_message 表，接收人可在站内查询。 */
@Component
public class InAppChannelAdapter implements MessageChannelPort {

    public static final String CHANNEL = "IN_APP";

    private final NotifyMessageRepository messageRepository;

    public InAppChannelAdapter(NotifyMessageRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    @Override
    public String channel() {
        return CHANNEL;
    }

    @Override
    public void deliver(NotifyMessage message) {
        messageRepository.save(message);
    }
}
