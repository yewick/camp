package com.camp.resource.application.service;

import com.camp.resource.application.port.ExpiryReminderPort;
import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.resource.domain.model.ResourceStatus;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.NotifyPort;
import com.camp.shared.port.ResourceType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 台账应用服务：多维筛选、CRUD、状态流转、到期提醒。 */
@Service
public class ResourceAppService implements ExpiryReminderPort {

    private static final int EXPIRY_WINDOW_DAYS = 30;

    private final CloudResourceRepository repository;
    private final NotifyPort notifyPort;

    public ResourceAppService(CloudResourceRepository repository, NotifyPort notifyPort) {
        this.repository = repository;
        this.notifyPort = notifyPort;
    }

    @Transactional(readOnly = true)
    public PageResult<CloudResource> search(ResourceFilter filter, int page, int size) {
        return repository.search(filter, page, size);
    }

    @Transactional(readOnly = true)
    public List<CloudResource> listAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public CloudResource getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("资源不存在: " + id));
    }

    /** 手工登记资源（唯一键冲突时刷新已有记录）。 */
    @Transactional
    public CloudResource register(String accountId, String providerResourceId, String name,
                                  ResourceType type, String region, String spec, Money monthlyCost,
                                  LocalDate expireDate, String project, String environment, String owner,
                                  Map<String, String> tags) {
        CloudResourceSnapshot snapshot = new CloudResourceSnapshot(
                accountId, providerResourceId, name, type, region, spec, monthlyCost, expireDate, tags);
        CloudResource resource = repository.findByAccountAndProviderId(accountId, providerResourceId)
                .map(existing -> {
                    existing.refreshFrom(snapshot);
                    return existing;
                })
                .orElseGet(() -> CloudResource.register(snapshot));
        resource.assignTo(project, environment, owner);
        repository.save(resource);
        return resource;
    }

    @Transactional
    public CloudResource edit(Long id, String project, String environment, String owner,
                              String name, String region, String spec, Money monthlyCost,
                              LocalDate expireDate, Map<String, String> tags) {
        CloudResource resource = getById(id);
        resource.edit(project, environment, owner, tags);
        resource.updateSpec(name, region, spec, monthlyCost, expireDate, null);
        repository.save(resource);
        return resource;
    }

    @Transactional
    public CloudResource transitStatus(Long id, String targetStatus) {
        CloudResource resource = getById(id);
        resource.transitTo(ResourceStatus.valueOf(targetStatus));
        repository.save(resource);
        return resource;
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(getById(id));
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
        return expiring.size();
    }
}
