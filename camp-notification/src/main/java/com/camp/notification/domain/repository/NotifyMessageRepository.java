package com.camp.notification.domain.repository;

import com.camp.notification.domain.model.NotifyMessage;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 通知消息仓储出站端口（站内信落库 + 查询）。 */
public interface NotifyMessageRepository {

    NotifyMessage save(NotifyMessage message);

    /** 按接收人查询（可空=全部），按 id 倒序。 */
    List<NotifyMessage> findByReceiver(String receiver);

    /** 某模板对某业务对象（refKey）最近一次发送时间，用于去重判断。 */
    Optional<Instant> findLatestSentAt(String templateCode, String receiver, String refKey);
}
