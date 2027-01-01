package com.camp.resource.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface CloudResourceMapper {

    List<Map<String, Object>> selectAll();

    Map<String, Object> selectByKey(Map<String, Object> params);

    Map<String, Object> selectById(Long id);

    /** 多维筛选条件查询（动态 SQL）。 */
    List<Map<String, Object>> search(Map<String, Object> params);

    long countSearch(Map<String, Object> params);

    /** 唯一键 (account_id, provider_resource_id) 上的 upsert。 */
    int upsert(Map<String, Object> params);

    int update(Map<String, Object> params);

    int deleteById(Long id);
}
