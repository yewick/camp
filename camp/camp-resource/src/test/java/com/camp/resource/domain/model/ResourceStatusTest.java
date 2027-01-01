package com.camp.resource.domain.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourceStatusTest {

    @Test
    void happyPathRunningToReleased() {
        assertTrue(ResourceStatus.RUNNING.canTransitTo(ResourceStatus.SUSPECTED_IDLE));
        assertTrue(ResourceStatus.SUSPECTED_IDLE.canTransitTo(ResourceStatus.PENDING_CONFIRM));
        assertTrue(ResourceStatus.PENDING_CONFIRM.canTransitTo(ResourceStatus.RELEASED));
    }

    @Test
    void runningCannotSkipToPendingConfirm() {
        assertFalse(ResourceStatus.RUNNING.canTransitTo(ResourceStatus.PENDING_CONFIRM));
    }

    @Test
    void releasedIsTerminal() {
        for (ResourceStatus target : ResourceStatus.values()) {
            assertFalse(ResourceStatus.RELEASED.canTransitTo(target));
        }
    }

    @Test
    void aggregateRejectsIllegalTransition() {
        CloudResource resource = CloudResource.register(
                new com.camp.shared.port.CloudResourceSnapshot("acc-1", "i-1", "n",
                        com.camp.shared.port.ResourceType.ECS, "r", "s", com.camp.shared.model.Money.ZERO, null, null));
        assertThrows(IllegalStateException.class,
                () -> resource.transitTo(ResourceStatus.PENDING_CONFIRM));
    }
}
