package com.camp.notification.domain.service;

import java.time.Duration;
import java.time.Instant;

/**
 * 闲置预警通知去重策略：按“一次闲置事件”为边界决定是否发送。
 * 新进入疑似闲置 → 必发；持续闲置 → 窗口内不重复，超过 recheckDays 天才复催一次（<=0 表示不复催，只首次提醒）。
 */
public class IdleWarningPolicy {

    public boolean shouldNotify(boolean newlyIdle, Instant lastNotifiedAt, Instant now, int recheckDays) {
        if (newlyIdle) {
            return true;
        }
        if (lastNotifiedAt == null) {
            // 历史数据兜底：不清楚是否提醒过，宁可提醒一次
            return true;
        }
        if (recheckDays <= 0) {
            return false;
        }
        return !now.isBefore(lastNotifiedAt.plus(Duration.ofDays(recheckDays)));
    }
}
