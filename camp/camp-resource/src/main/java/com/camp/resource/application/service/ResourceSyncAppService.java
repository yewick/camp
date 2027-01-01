package com.camp.resource.application.service;

import com.camp.resource.application.port.SyncIdempotencyPort;
import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudResourceSnapshot;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

/**
 * 多账号资源同步：拉取快照后按 (accountId, providerResourceId) 幂等入库。
 * 并发保护：同一账号同一时刻只允许一个同步任务执行（Redis 幂等锁，TTL 覆盖单次同步时长）。
 */
@Service
public class ResourceSyncAppService {

    private static final Duration SYNC_LOCK_TTL = Duration.ofMinutes(5);

    private final CloudProviderPort cloudProviderPort;
    private final CloudResourceRepository repository;
    private final SyncIdempotencyPort idempotencyPort;

    public ResourceSyncAppService(CloudProviderPort cloudProviderPort, CloudResourceRepository repository,
                                  SyncIdempotencyPort idempotencyPort) {
        this.cloudProviderPort = cloudProviderPort;
        this.repository = repository;
        this.idempotencyPort = idempotencyPort;
    }

    /**
     * 同步一个账号。返回本次实际入库/刷新条数；若同账号已有同步在执行则返回 -1（跳过）。
     */
    public int syncAccount(String accountId) {
        int[] result = {0};
        boolean ran = idempotencyPort.tryRun("camp:sync:" + accountId, SYNC_LOCK_TTL, () -> {
            result[0] = doSync(accountId);
            return result[0];
        });
        if (!ran) {
            return -1;
        }
        return result[0];
    }

    private int doSync(String accountId) {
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
