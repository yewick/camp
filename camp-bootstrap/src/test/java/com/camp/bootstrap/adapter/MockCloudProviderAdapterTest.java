package com.camp.bootstrap.adapter;

import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudProviderPort.CloudActionReceipt;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MockCloudProviderAdapterTest {

    private final MockCloudProviderAdapter adapter = new MockCloudProviderAdapter();

    @Test
    void listsDemoDatasetPerAccount() {
        assertEquals(2, adapter.listResources("acc-prod-01").size());
        assertEquals(2, adapter.listResources("acc-finance-02").size());
        assertTrue(adapter.listResources("unknown-account").isEmpty());
    }

    @Test
    void datasetCoversAllResourceTypes() {
        Set<ResourceType> types = adapter.listResources("acc-prod-01").stream()
                .map(s -> s.type())
                .collect(Collectors.toSet());
        types.addAll(adapter.listResources("acc-finance-02").stream().map(s -> s.type()).toList());
        assertEquals(Set.of(ResourceType.ECS, ResourceType.RDS, ResourceType.OSS, ResourceType.SLB), types);
    }

    @Test
    void datasetResourcesCarryOwnershipFields() {
        adapter.listResources("acc-prod-01").forEach(s -> {
            assertTrue(s.project() != null && !s.project().isBlank(), s.name() + " missing project");
            assertTrue(s.environment() != null && !s.environment().isBlank(), s.name() + " missing environment");
            assertTrue(s.owner() != null && !s.owner().isBlank(), s.name() + " missing owner");
        });
        adapter.listResources("acc-finance-02").forEach(s -> {
            assertTrue(s.project() != null && !s.project().isBlank(), s.name() + " missing project");
            assertTrue(s.environment() != null && !s.environment().isBlank(), s.name() + " missing environment");
            assertTrue(s.owner() != null && !s.owner().isBlank(), s.name() + " missing owner");
        });
    }

    @Test
    void lifecycleActionReturnsReceiptWithUniqueExternalRef() {
        CloudActionReceipt a = adapter.executeResourceLifecycle("i-0a1b2c3d", CloudProviderPort.ActionType.RELEASE);
        CloudActionReceipt b = adapter.executeResourceLifecycle("i-0a1b2c3d", CloudProviderPort.ActionType.RELEASE);

        assertEquals("MOCK-RELEASE", a.externalRef().substring(0, "MOCK-RELEASE".length()));
        assertTrue(a.externalRef().startsWith("MOCK-RELEASE-"));
        assertNotEquals(a.externalRef(), b.externalRef());
        assertThrows(IllegalStateException.class,
                () -> adapter.executeResourceLifecycle(" ", CloudProviderPort.ActionType.RENEW));
    }
}
