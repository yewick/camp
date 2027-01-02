package com.camp.notification.domain.model;

import java.time.Instant;

/**
 * 通知消息聚合：记录模板编码、渲染后的正文与接收人。
 * channel 为投递渠道（IN_APP / MAIL）；refKey 为业务关联键（如闲置预警的资源标识 accountId:providerResourceId），
 * 可空，用于按业务对象查询最近一次提醒时间。
 */
public record NotifyMessage(String templateCode, String receiver, String title, String content,
                            String channel, String refKey, Instant sentAt) {
}
