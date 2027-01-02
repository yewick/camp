package com.camp.resource.application.service;

import com.camp.resource.application.port.ExpiryReminderPort;
import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.model.ResourceStatus;
import com.camp.resource.domain.model.ResourceTag;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.resource.domain.repository.ResourceTagRepository;
import com.camp.shared.model.Money;
import com.camp.shared.model.NotFoundException;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.NotifyPort;
import com.camp.shared.port.ResourceLifecyclePort;
import com.camp.shared.port.ResourceStatusPort;
import com.camp.shared.port.ResourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 台账应用服务：多维筛选、CRUD、状态流转、标签、到期提醒。 */
@Service
public class ResourceAppService implements ExpiryReminderPort, ResourceStatusPort, ResourceLifecyclePort {

    private static final int EXPIRY_WINDOW_DAYS = 30;
    private static final Logger log = LoggerFactory.getLogger(ResourceAppService.class);

    private final CloudResourceRepository repository;
    private final ResourceTagRepository tagRepository;
    private final NotifyPort notifyPort;

    public ResourceAppService(CloudResourceRepository repository, ResourceTagRepository tagRepository,
                              NotifyPort notifyPort) {
        this.repository = repository;
        this.tagRepository = tagRepository;
        this.notifyPort = notifyPort;
    }

    @Transactional(readOnly = true)
    public PageResult<CloudResource> search(ResourceFilter filter, int page, int size) {
        PageResult<CloudResource> result = repository.search(filter, page, size);
        log.debug("[查询] 资源列表 filter={} page={} size={} total={}", filter, page, size, result.total());
        return result;
    }

    @Transactional(readOnly = true)
    public List<CloudResource> listAll() {
        List<CloudResource> all = repository.findAll();
        log.debug("[查询] 全部资源 count={}", all.size());
        return all;
    }

    @Transactional(readOnly = true)
    public CloudResource getById(Long id) {
        CloudResource resource = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("资源不存在: " + id));
        log.debug("[查询] 资源详情 id={} name={}", resource.getId(), resource.getName());
        return resource;
    }

    /** 手工登记资源（唯一键冲突时刷新已有记录）。标签同步写入独立标签表。 */
    @Transactional
    public CloudResource register(String accountId, String providerResourceId, String name,
                                  ResourceType type, String region, String spec, Money monthlyCost,
                                  LocalDate expireDate, String project, String environment, String owner,
                                  Map<String, String> tags) {
        CloudResourceSnapshot snapshot = new CloudResourceSnapshot(
                accountId, providerResourceId, name, type, region, spec, monthlyCost, expireDate, tags);
        var existingOpt = repository.findByAccountAndProviderId(accountId, providerResourceId);
        CloudResource resource = existingOpt
                .map(existing -> {
                    existing.refreshFrom(snapshot);
                    return existing;
                })
                .orElseGet(() -> CloudResource.register(snapshot));
        resource.assignTo(project, environment, owner);
        repository.save(resource);
        syncTags(resource);
        log.info("[新增] 资源登记{} id={} account={} providerId={} type={}",
                existingOpt.isPresent() ? "（已存在，刷新）" : "", resource.getId(), accountId, providerResourceId, type);
        return resource;
    }

    @Transactional
    public CloudResource edit(Long id, String project, String environment, String owner,
                              String name, String region, String spec, Money monthlyCost,
                              LocalDate expireDate, Map<String, String> tags) {
        CloudResource resource = getById(id);
        String oldProject = resource.getProject();
        String oldOwner = resource.getOwner();
        resource.edit(project, environment, owner, tags);
        resource.updateSpec(name, region, spec, monthlyCost, expireDate, null);
        repository.save(resource);
        if (tags != null) {
            syncTags(resource);
        }
        log.info("[修改] 资源编辑 id={} project={}->{} owner={}->{} tagsUpdated={}",
                id, oldProject, resource.getProject(), oldOwner, resource.getOwner(), tags != null);
        return resource;
    }

    /** 给资源打标签（同 key 覆盖）。 */
    @Transactional
    public CloudResource putTag(Long id, String key, String value) {
        CloudResource resource = getById(id);
        ResourceTag tag = resource.putTag(key, value);
        repository.save(resource);
        tagRepository.save(id, tag);
        log.info("[新增] 资源标签 id={} key={} value={}", id, key, value);
        return resource;
    }

    /** 移除标签（幂等：不存在也不报错）。 */
    @Transactional
    public CloudResource removeTag(Long id, String key) {
        CloudResource resource = getById(id);
        resource.removeTag(key);
        repository.save(resource);
        tagRepository.deleteByKey(id, key);
        log.info("[删除] 资源标签 id={} key={}", id, key);
        return resource;
    }

    /** 标签统计：key -> 出现次数。 */
    @Transactional(readOnly = true)
    public Map<String, Long> tagKeyStats() {
        Map<String, Long> stats = tagRepository.countByKey();
        log.debug("[查询] 标签 key 统计 keys={}", stats.size());
        return stats;
    }

    /** 标签统计：key -> value -> 出现次数。 */
    @Transactional(readOnly = true)
    public Map<String, Map<String, Long>> tagKeyValueStats() {
        Map<String, Map<String, Long>> stats = tagRepository.countByKeyValue();
        log.debug("[查询] 标签 key-value 统计 keys={}", stats.size());
        return stats;
    }

    /** 把聚合上的全部标签同步到独立标签表（覆盖式）。 */
    private void syncTags(CloudResource resource) {
        if (resource.getId() == null) {
            return;
        }
        tagRepository.deleteAll(resource.getId());
        for (Map.Entry<String, String> e : resource.getTags().entrySet()) {
            tagRepository.save(resource.getId(), new ResourceTag(e.getKey(), e.getValue()));
        }
    }

    @Transactional
    public CloudResource transitStatus(Long id, String targetStatus) {
        CloudResource resource = getById(id);
        ResourceStatus from = resource.getStatus();
        resource.transitTo(ResourceStatus.valueOf(targetStatus));
        repository.save(resource);
        log.info("[修改] 资源状态流转 id={} {} -> {}", id, from, resource.getStatus());
        return resource;
    }

    /** 闲置识别回写：运行中 → 疑似闲置；已疑似闲置/已释放/不存在时返回 false（幂等）。 */
    @Override
    @Transactional
    public boolean markSuspectedIdle(String accountId, String providerResourceId) {
        CloudResource resource = repository.findByAccountAndProviderId(accountId, providerResourceId).orElse(null);
        if (resource == null) {
            log.warn("[修改] 标记疑似闲置失败，资源不存在 account={} providerId={}", accountId, providerResourceId);
            return false;
        }
        if (resource.getStatus() != ResourceStatus.RUNNING) {
            log.debug("[修改] 资源非运行中，跳过标记疑似闲置 id={} status={}", resource.getId(), resource.getStatus());
            return false;
        }
        resource.transitTo(ResourceStatus.SUSPECTED_IDLE);
        repository.save(resource);
        log.info("[修改] 资源状态流转 id={} account={} providerId={} RUNNING -> SUSPECTED_IDLE",
                resource.getId(), accountId, providerResourceId);
        return true;
    }

    /** 续费窗口：到期日距今不足一年的资源续费后从今天起算一年。 */
    private static final int RENEW_MONTHS = 12;

    /** 工单审批通过联动：资源进入待确认（已释放资源不流转）。 */
    @Override
    @Transactional
    public boolean markPendingConfirm(String providerResourceId) {
        CloudResource resource = findByProviderId(providerResourceId, "审批通过联动");
        if (resource == null) {
            return false;
        }
        if (resource.getStatus() == ResourceStatus.PENDING_CONFIRM) {
            log.debug("[修改] 资源已处于待确认，跳过 id={} providerId={}", resource.getId(), providerResourceId);
            return false;
        }
        ResourceStatus from = resource.getStatus();
        resource.applyApprovalTransit(ResourceStatus.PENDING_CONFIRM);
        repository.save(resource);
        log.info("[修改] 资源状态流转（工单审批通过） id={} providerId={} {} -> PENDING_CONFIRM",
                resource.getId(), providerResourceId, from);
        return true;
    }

    /** 工单释放执行完成：资源置为已释放（任意非 RELEASED 状态均可释放）。 */
    @Override
    @Transactional
    public boolean markReleased(String providerResourceId) {
        CloudResource resource = findByProviderId(providerResourceId, "工单释放联动");
        if (resource == null) {
            return false;
        }
        if (resource.getStatus() == ResourceStatus.RELEASED) {
            log.debug("[修改] 资源已释放，跳过 id={} providerId={}", resource.getId(), providerResourceId);
            return false;
        }
        ResourceStatus from = resource.getStatus();
        resource.applyApprovalTransit(ResourceStatus.RELEASED);
        repository.save(resource);
        log.info("[修改] 资源状态流转（工单释放） id={} providerId={} {} -> RELEASED",
                resource.getId(), providerResourceId, from);
        return true;
    }

    /** 工单续费执行完成：到期日顺延一年（已释放资源不续费）。 */
    @Override
    @Transactional
    public boolean extendExpire(String providerResourceId) {
        CloudResource resource = findByProviderId(providerResourceId, "工单续费联动");
        if (resource == null || resource.getStatus() == ResourceStatus.RELEASED) {
            return false;
        }
        LocalDate today = LocalDate.now();
        LocalDate oldExpire = resource.getExpireDate();
        LocalDate newExpire = oldExpire == null || oldExpire.isBefore(today.plusMonths(RENEW_MONTHS))
                ? today.plusMonths(RENEW_MONTHS)
                : oldExpire.plusMonths(RENEW_MONTHS);
        resource.renewExpireDate(newExpire);
        repository.save(resource);
        log.info("[修改] 资源续费 id={} providerId={} expireDate {} -> {}",
                resource.getId(), providerResourceId, oldExpire, newExpire);
        return true;
    }

    private CloudResource findByProviderId(String providerResourceId, String scene) {
        List<CloudResource> matches = repository.findAll().stream()
                .filter(r -> r.getProviderResourceId().equals(providerResourceId))
                .toList();
        if (matches.isEmpty()) {
            log.warn("[修改] {} 未命中台账 providerId={}", scene, providerResourceId);
            return null;
        }
        if (matches.size() > 1) {
            log.warn("[修改] {} 命中多条台账记录，取第一条 id={} providerId={} 共{}条",
                    scene, matches.get(0).getId(), providerResourceId, matches.size());
        }
        return matches.get(0);
    }

    /** 全部未释放资源（供闲置判定遍历）。 */
    @Override
    @Transactional(readOnly = true)
    public List<ResourceBrief> listActiveResources() {
        List<ResourceBrief> active = repository.findAll().stream()
                .filter(r -> r.getStatus() != ResourceStatus.RELEASED)
                .map(r -> new ResourceBrief(r.getAccountId(), r.getProviderResourceId(), r.getName(),
                        ResourceType.valueOf(r.getResourceType()), r.getOwner()))
                .toList();
        log.debug("[查询] 活跃资源（非已释放） count={}", active.size());
        return active;
    }

    @Transactional
    public void delete(Long id) {
        CloudResource resource = getById(id);
        tagRepository.deleteAll(id);
        repository.delete(resource);
        log.info("[删除] 资源删除 id={} name={} account={}", id, resource.getName(), resource.getAccountId());
    }

    /** 到期提醒：临期（30 天内）资源通知负责人，返回提醒数量。 */
    @Override
    @Transactional(readOnly = true)
    public int remindExpiring() {
        List<CloudResource> expiring = repository.findExpiring(LocalDate.now(), EXPIRY_WINDOW_DAYS);
        for (CloudResource resource : expiring) {
            notifyPort.send("RESOURCE_EXPIRING", resource.getOwner() == null ? "unknown" : resource.getOwner(),
                    Map.of("resourceName", resource.getName(),
                            "accountId", resource.getAccountId(),
                            "expireDate", String.valueOf(resource.getExpireDate())));
        }
        log.info("[操作] 到期提醒发送完成 窗口={}天 提醒数={}", EXPIRY_WINDOW_DAYS, expiring.size());
        return expiring.size();
    }
}
