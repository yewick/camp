package com.camp.idle.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface IdleRecordMapper {

    int insert(Map<String, Object> params);

    Map<String, Object> selectById(Long id);

    List<Map<String, Object>> search(Map<String, Object> params);
}
