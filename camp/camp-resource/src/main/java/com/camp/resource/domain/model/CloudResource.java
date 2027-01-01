package com.camp.resource.domain.model;

import com.camp.shared.model.Money;
import com.camp.shared.port.CloudResourceSnapshot;

import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** 云资源聚合根。业务唯一键：(accountId, providerResourceId)。 */
public class CloudResource {

    private Long id;
    private final String accountId;
    private final String providerResourceId;
    private String name;
    private final String resourceType;
    private String region;
    private String spec;
    private String project;
    private String environment;
    private String owner;
    private Money monthlyCost;
    private LocalDate expireDate;
    private Map<String, String> tags;
    private ResourceStatus status;

    private CloudResource(CloudResourceSnapshot snapshot) {
        this.accountId = Objects.requireNonNull(snapshot.accountId());
        this.providerResourceId = Objects.requireNonNull(snapshot.providerResourceId());
        this.name = snapshot.name();
        this.resourceType = snapshot.type().name();
        this.region = snapshot.region();
        this.spec = snapshot.spec();
        this.monthlyCost = snapshot.monthlyCost();
        this.expireDate = snapshot.expireDate();
        this.tags = new HashMap<>(snapshot.tags() == null ? Map.of() : snapshot.tags());
        this.status = ResourceStatus.RUNNING;
    }

    /** 首次同步入库。 */
    public static CloudResource register(CloudResourceSnapshot snapshot) {
        return new CloudResource(snapshot);
    }

    /** 再次同步：刷新快照字段但不改变状态与归属信息，保证幂等。 */
    public void refreshFrom(CloudResourceSnapshot snapshot) {
        this.name = snapshot.name();
        this.region = snapshot.region();
        this.spec = snapshot.spec();
        this.monthlyCost = snapshot.monthlyCost();
        this.expireDate = snapshot.expireDate();
        this.tags = new HashMap<>(snapshot.tags() == null ? Map.of() : snapshot.tags());
    }

    public void assignTo(String project, String environment, String owner) {
        this.project = project;
        this.environment = environment;
        this.owner = owner;
    }

    /** 状态转移入口：非法转移抛领域异常。 */
    public void transitTo(ResourceStatus target) {
        if (!status.canTransitTo(target)) {
            throw new IllegalStateException(
                    "资源 " + providerResourceId + " 不允许从 " + status + " 转移到 " + target);
        }
        this.status = target;
    }

    public boolean isExpiringWithin(LocalDate today, int days) {
        return expireDate != null && !today.isAfter(expireDate)
                && !expireDate.isAfter(today.plusDays(days));
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getAccountId() { return accountId; }
    public String getProviderResourceId() { return providerResourceId; }
    public String getName() { return name; }
    public String getResourceType() { return resourceType; }
    public String getRegion() { return region; }
    public String getSpec() { return spec; }
    public String getProject() { return project; }
    public String getEnvironment() { return environment; }
    public String getOwner() { return owner; }
    public Money getMonthlyCost() { return monthlyCost; }
    public LocalDate getExpireDate() { return expireDate; }
    public Map<String, String> getTags() { return Collections.unmodifiableMap(tags); }
    public ResourceStatus getStatus() { return status; }
}
