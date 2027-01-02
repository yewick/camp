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
        this.project = snapshot.project();
        this.environment = snapshot.environment();
        this.owner = snapshot.owner();
        this.status = ResourceStatus.RUNNING;
    }

    /** 首次同步入库。 */
    public static CloudResource register(CloudResourceSnapshot snapshot) {
        return new CloudResource(snapshot);
    }

    /**
     * 再次同步：刷新快照字段，归属信息仅在快照非空时覆盖（避免覆盖人工补齐的归属），
     * 不改变状态，保证幂等。
     */
    public void refreshFrom(CloudResourceSnapshot snapshot) {
        this.name = snapshot.name();
        this.region = snapshot.region();
        this.spec = snapshot.spec();
        this.monthlyCost = snapshot.monthlyCost();
        this.expireDate = snapshot.expireDate();
        this.tags = new HashMap<>(snapshot.tags() == null ? Map.of() : snapshot.tags());
        if (snapshot.project() != null) this.project = snapshot.project();
        if (snapshot.environment() != null) this.environment = snapshot.environment();
        if (snapshot.owner() != null) this.owner = snapshot.owner();
    }

    public void assignTo(String project, String environment, String owner) {
        this.project = project;
        this.environment = environment;
        this.owner = owner;
    }

    /** 人工编辑：负责人、项目、环境、标签。 */
    public void edit(String project, String environment, String owner, Map<String, String> tags) {
        assignTo(project, environment, owner);
        if (tags != null) {
            this.tags = new HashMap<>(tags);
        }
    }

    /** 打标（覆盖同 key）：返回本次写入的标签，便于同步到独立标签表。 */
    public ResourceTag putTag(String key, String value) {
        ResourceTag tag = new ResourceTag(key, value);
        this.tags.put(tag.key(), tag.value());
        return tag;
    }

    /** 去标：key 不存在时返回 false（幂等）。 */
    public boolean removeTag(String key) {
        return this.tags.remove(key) != null;
    }

    public void updateSpec(String name, String region, String spec, Money monthlyCost,
                           LocalDate expireDate, Map<String, String> tags) {
        if (name != null && !name.isBlank()) this.name = name;
        if (region != null) this.region = region;
        if (spec != null) this.spec = spec;
        if (monthlyCost != null) this.monthlyCost = monthlyCost;
        if (expireDate != null) this.expireDate = expireDate;
        if (tags != null) this.tags = new HashMap<>(tags);
    }

    /** 状态转移入口：非法转移抛领域异常。 */
    public void transitTo(ResourceStatus target) {
        if (!status.canTransitTo(target)) {
            throw new IllegalStateException(
                    "资源 " + providerResourceId + " 不允许从 " + status + " 转移到 " + target);
        }
        this.status = target;
    }

    /** 续费：到期日更新为新的日期（不经过状态机）。 */
    public void renewExpireDate(LocalDate newExpireDate) {
        this.expireDate = newExpireDate;
    }

    /**
     * 审批驱动的流转（工单审批通过 → PENDING_CONFIRM，工单释放 → RELEASED）：
     * 已有审批依据，跳过了“疑似闲置 → 待确认”的人工链路，因此不受转移表逐步约束，
     * 但仍拒绝从已释放状态再次流转，以及非审批驱动目标。
     */
    public void applyApprovalTransit(ResourceStatus target) {
        if (target != ResourceStatus.PENDING_CONFIRM && target != ResourceStatus.RELEASED) {
            throw new IllegalArgumentException("审批驱动流转仅支持 PENDING_CONFIRM / RELEASED: " + target);
        }
        if (status == ResourceStatus.RELEASED) {
            throw new IllegalStateException("资源 " + providerResourceId + " 已释放，不允许再流转到 " + target);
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
