package com.camp.resource.application.service;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudResourceSnapshot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 多账号资源同步：拉取快照后按 (accountId, providerResourceId) 幂等入库。
 * 定时触发与分布式锁/幂等键将在 M2 接入（见 docs/architecture.md §5）。
 */
@Service
public class ResourceSyncAppService {

    private final CloudProviderPort cloudProviderPort;
    private final CloudResourceRepository repository;

    public ResourceSyncAppService(CloudProviderPort cloudProviderPort, CloudResourceRepository repository) {
        this.cloudProviderPort = cloudProviderPort;
        this.repository = repository;
    }

    @Transactional
    public int syncAccount(String accountId) {
        List<CloudResourceSnapshot> snapshots = cloudProviderPort.listResources(accountId);
        int synced = 0;
        for (CloudResourceSnapshot snapshot : snapshots) {
            CloudResource resource = repository
                    .findByAccountAndProviderId(snapshot.accountId(), snapshot.providerResourceId())
                    .map(existing -> {
                        existing.refreshFrom(snapshot);
                        return existing;
                    })
                    .orElseGet(() -> CloudResource.register(snapshot));
            repository.save(resource);
            synced++;
        }
        return synced;
    }
}
