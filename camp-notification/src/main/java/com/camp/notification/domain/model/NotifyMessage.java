package com.camp.notification.domain.model;

import java.time.Instant;

/** 通知消息聚合：记录模板编码、渲染后的正文与接收人。 */
public record NotifyMessage(String templateCode, String receiver, String title, String content, Instant sentAt) {
}
