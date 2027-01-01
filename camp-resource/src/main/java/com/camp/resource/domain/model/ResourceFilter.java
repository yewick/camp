package com.camp.resource.domain.model;

import com.camp.shared.port.ResourceType;

/** 台账多维筛选条件（账号 / 项目 / 环境 / 类型 / 标签 / 状态 / 关键字）。 */
public record ResourceFilter(
        String accountId,
        String project,
        String environment,
        ResourceType type,
        String status,
        String tagKey,
        String tagValue,
        String keyword
) {
    public boolean isEmpty() {
        return accountId == null && project == null && environment == null && type == null
                && status == null && tagKey == null && keyword == null;
    }
}
