package com.camp.shared.port;

import java.util.List;

/** 跨上下文端口：camp-idle 通过本端口读取台账并回写“疑似闲置”状态，实现位于 camp-resource。 */
public interface ResourceStatusPort {

    /** 列出全部未释放（非 RELEASED）资源，供闲置判定遍历。 */
    List<ResourceBrief> listActiveResources();

    /**
     * 把资源标记为 SUSPECTED_IDLE。
     *
     * @return 本次是否发生状态流转；资源已处于 SUSPECTED_IDLE 时返回 false（幂等），不存在或已释放返回 false
     */
    boolean markSuspectedIdle(String accountId, String providerResourceId);

    record ResourceBrief(String accountId, String providerResourceId, String name,
                         ResourceType resourceType, String owner) {
    }
}
