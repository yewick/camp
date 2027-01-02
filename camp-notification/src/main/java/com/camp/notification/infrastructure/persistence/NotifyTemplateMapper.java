package com.camp.notification.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface NotifyTemplateMapper {

    Map<String, Object> selectByCode(String code);

    List<Map<String, Object>> selectAll();

    int upsert(Map<String, Object> params);

    int deleteByCode(String code);
}
