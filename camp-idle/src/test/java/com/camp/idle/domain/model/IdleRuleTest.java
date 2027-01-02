package com.camp.idle.domain.model;

import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdleRuleTest {

    @Test
    void validatesOnCreateAndUpdate() {
        assertThrows(IllegalArgumentException.class, () -> new IdleRule(null, "", null, 3, 5, 10, true));
        assertThrows(IllegalArgumentException.class, () -> new IdleRule(null, "r", null, 0, 5, 10, true));
        assertThrows(IllegalArgumentException.class, () -> new IdleRule(null, "r", null, 3, -1, 10, true));
        assertThrows(IllegalArgumentException.class, () -> new IdleRule(null, "r", null, 3, 5, -1, true));

        IdleRule rule = new IdleRule(1L, "r", null, 3, 5, 10, true);
        assertThrows(IllegalArgumentException.class, () -> rule.update("r2", null, 3, 101, 10));
        rule.update("r2", ResourceType.ECS, 5, 8.5, 20);
        assertEquals("r2", rule.getName());
        assertEquals(5, rule.getConsecutiveDays());
    }

    @Test
    void appliesToResourceType() {
        IdleRule all = new IdleRule(1L, "all", null, 3, 5, 10, true);
        IdleRule ecs = new IdleRule(2L, "ecs", ResourceType.ECS, 3, 5, 10, true);
        assertTrue(all.appliesTo(ResourceType.SLB));
        assertTrue(ecs.appliesTo(ResourceType.ECS));
        assertFalse(ecs.appliesTo(ResourceType.RDS));
    }

    @Test
    void enableDisable() {
        IdleRule rule = new IdleRule(1L, "r", null, 3, 5, 10, true);
        rule.disable();
        assertFalse(rule.isEnabled());
        rule.enable();
        assertTrue(rule.isEnabled());
    }
}
