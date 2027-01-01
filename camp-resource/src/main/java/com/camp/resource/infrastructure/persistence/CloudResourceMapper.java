package com.camp.resource.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface CloudResourceMapper {

    List<Map<String, Object>> selectAll();

    Map<String, Object> selectByKey(Map<String, Object> params);

    /** 唯一键 (account_id, provider_resource_id) 上的 upsert。 */
    int upsert(Map<String, Object> params);
}
