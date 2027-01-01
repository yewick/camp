package com.camp.resource.domain.repository;

import com.camp.resource.domain.model.ResourceTag;

import java.util.List;
import java.util.Map;

/** 标签仓储出站端口：独立 tag 表，按 (resource_id, key) 唯一。 */
public interface ResourceTagRepository {

    /** 某资源的全部标签。 */
    List<ResourceTag> findByResourceId(Long resourceId);

    /** 覆盖写一个标签。 */
    void save(Long resourceId, ResourceTag tag);

    void deleteByKey(Long resourceId, String key);

    void deleteAll(Long resourceId);

    /** 给多个资源批量写同一标签（按标签筛选回填）。 */
    void saveBatch(List<Long> resourceIds, ResourceTag tag);

    /** 标签统计：key -> 出现次数。可按资源维度过滤（可为 null）。 */
    Map<String, Long> countByKey();

    /** 标签统计：key -> (value -> 次数)。 */
    Map<String, Map<String, Long>> countByKeyValue();
}
