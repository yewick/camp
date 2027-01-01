package com.camp.shared.port;

import com.camp.shared.model.Money;

import java.time.LocalDate;
import java.util.Map;

/** 从云厂商拉取到的单个资源快照（防腐层之后的本系统语言）。 */
public record CloudResourceSnapshot(
        String accountId,
        String providerResourceId,
        String name,
        ResourceType type,
        String region,
        String spec,
        Money monthlyCost,
        LocalDate expireDate,
        Map<String, String> tags
) {
}
