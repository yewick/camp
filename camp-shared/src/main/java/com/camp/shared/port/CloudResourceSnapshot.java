package com.camp.shared.port;

import com.camp.shared.model.Money;

import java.time.LocalDate;
import java.util.Map;

/**
 * 从云厂商拉取到的单个资源快照（防腐层之后的本系统语言）。
 * project/environment/owner 为可选归属信息：云厂商侧只能提供标签与系统元数据，
 * 实际场景中多为空，由人工在台账编辑时补齐。
 */
public record CloudResourceSnapshot(
        String accountId,
        String providerResourceId,
        String name,
        ResourceType type,
        String region,
        String spec,
        Money monthlyCost,
        LocalDate expireDate,
        Map<String, String> tags,
        String project,
        String environment,
        String owner
) {
    /** 仅含云厂商字段的快照，归属信息留空。 */
    public CloudResourceSnapshot(String accountId, String providerResourceId, String name, ResourceType type,
                                 String region, String spec, Money monthlyCost, LocalDate expireDate,
                                 Map<String, String> tags) {
        this(accountId, providerResourceId, name, type, region, spec, monthlyCost, expireDate, tags,
                null, null, null);
    }
}
