package com.camp.resource.application.service;

import com.camp.resource.application.port.SyncIdempotencyPort;
import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.ResourceTag;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.resource.domain.repository.ResourceTagRepository;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudResourceSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 多账号资源同步：拉取快照后按 (accountId, providerResourceId) 幂等入库。
 * 并发保护：同一账号同一时刻只允许一个同步任务执行（Redis 幂等锁，TTL 覆盖单次同步时长）。
 * 标签同步：同步入库后按资源标签覆盖式刷新 resource_tag，保证标签筛选/统计可见。
 */
@Service
public class ResourceSyncAppService {

    private static final Duration SYNC_LOCK_TTL = Duration.ofMinutes(5);
    private static final Logger log = LoggerFactory.getLogger(ResourceSyncAppService.class);

    private final CloudProviderPort cloudProviderPort;
    private final CloudResourceRepository repository;
    private final ResourceTagRepository tagRepository;
    private final SyncIdempotencyPort idempotencyPort;

    public ResourceSyncAppService(CloudProviderPort cloudProviderPort, CloudResourceRepository repository,
                                  ResourceTagRepository tagRepository, SyncIdempotencyPort idempotencyPort) {
        this.cloudProviderPort = cloudProviderPort;
        this.repository = repository;
        this.tagRepository = tagRepository;
        this.idempotencyPort = idempotencyPort;
    }

    /**
     * 同步一个账号。返回本次实际入库/刷新条数；若同账号已有同步在执行则返回 -1（跳过）。
     */
    public int syncAccount(String accountId) {
        log.info("[同步] 开始同步账号资源 account={}", accountId);
        int[] result = {0};
        boolean ran = idempotencyPort.tryRun("camp:sync:" + accountId, SYNC_LOCK_TTL, () -> {
            result[0] = doSync(accountId);
            return result[0];
        });
        if (!ran) {
            log.warn("[同步] 账号已有同步任务在执行，跳过 account={}", accountId);
            return -1;
        }
        log.info("[同步] 账号同步完成 account={} synced={}", accountId, result[0]);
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
            syncTags(resource);
            synced++;
        }
        return synced;
    }

    /** 覆盖式同步标签到独立标签表（与 ResourceAppService 编辑/登记路径保持一致）。 */
    private void syncTags(CloudResource resource) {
        if (resource.getId() == null) {
            return;
        }
        tagRepository.deleteAll(resource.getId());
        for (Map.Entry<String, String> e : resource.getTags().entrySet()) {
            tagRepository.save(resource.getId(), new ResourceTag(e.getKey(), e.getValue()));
        }
    }
}
