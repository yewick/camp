package com.camp.cost.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface CostRecordMapper {

    int deleteByMonth(String month);

    int batchInsert(@Param("records") List<Map<String, Object>> records);

    List<Map<String, Object>> sumByProject(String month);

    List<Map<String, Object>> selectByMonth(String month);
}
