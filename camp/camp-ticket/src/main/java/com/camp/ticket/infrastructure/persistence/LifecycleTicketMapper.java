package com.camp.ticket.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.Map;

@Mapper
public interface LifecycleTicketMapper {

    Map<String, Object> selectById(Long id);

    int insert(Map<String, Object> params);
}
