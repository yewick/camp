package com.camp.cost.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface BudgetMapper {

    List<Map<String, Object>> selectAll();

    Map<String, Object> selectById(Long id);

    Map<String, Object> selectByProjectAndMonth(Map<String, Object> params);

    List<Map<String, Object>> selectByMonth(String month);

    int insert(Map<String, Object> params);

    int update(Map<String, Object> params);

    int deleteById(Long id);
}
