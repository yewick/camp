package com.camp.resource.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface ResourceTagMapper {

    List<Map<String, Object>> selectByResourceId(Long resourceId);

    int upsert(Map<String, Object> params);

    int deleteByKey(Map<String, Object> params);

    int deleteAll(Long resourceId);

    List<Map<String, Object>> countByKey();

    List<Map<String, Object>> countByKeyValue();
}
