package com.camp.idle.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface IdleRuleMapper {

    List<Map<String, Object>> selectAll();

    List<Map<String, Object>> selectEnabled();

    Map<String, Object> selectById(Long id);

    int insert(Map<String, Object> params);

    int update(Map<String, Object> params);

    int deleteById(Long id);
}
