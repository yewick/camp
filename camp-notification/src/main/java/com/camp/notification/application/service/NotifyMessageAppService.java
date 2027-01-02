package com.camp.notification.application.service;

import com.camp.notification.domain.model.NotifyMessage;
import com.camp.notification.domain.repository.NotifyMessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 通知消息查询（站内信列表）。 */
@Service
public class NotifyMessageAppService {

    private static final Logger log = LoggerFactory.getLogger(NotifyMessageAppService.class);

    private final NotifyMessageRepository repository;

    public NotifyMessageAppService(NotifyMessageRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<NotifyMessage> list(String receiver) {
        List<NotifyMessage> messages = repository.findByReceiver(receiver);
        log.debug("[查询] 通知消息 receiver={} count={}", receiver, messages.size());
        return messages;
    }
}
