package com.camp.notification.domain.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdleWarningPolicyTest {

    private final IdleWarningPolicy policy = new IdleWarningPolicy();
    private final Instant now = Instant.parse("2027-01-02T10:00:00Z");

    @Test
    void newIdleEventAlwaysNotifies() {
        assertTrue(policy.shouldNotify(true, now.minus(Duration.ofMinutes(1)), now, 7));
    }

    @Test
    void notifiesWhenNoHistory() {
        assertTrue(policy.shouldNotify(false, null, now, 7));
    }

    @Test
    void skipsWithinRecheckWindow() {
        assertFalse(policy.shouldNotify(false, now.minus(Duration.ofDays(1)), now, 7));
        assertFalse(policy.shouldNotify(false, now.minus(Duration.ofDays(6)), now, 7));
    }

    @Test
    void notifiesAtAndAfterRecheckWindow() {
        assertTrue(policy.shouldNotify(false, now.minus(Duration.ofDays(7)), now, 7));
        assertTrue(policy.shouldNotify(false, now.minus(Duration.ofDays(8)), now, 7));
    }

    @Test
    void nonPositiveRecheckDisablesRepeat() {
        assertFalse(policy.shouldNotify(false, now.minus(Duration.ofDays(30)), now, 0));
        assertFalse(policy.shouldNotify(false, now.minus(Duration.ofDays(30)), now, -1));
        // 新事件仍要提醒
        assertTrue(policy.shouldNotify(true, now.minus(Duration.ofDays(30)), now, 0));
    }
}
