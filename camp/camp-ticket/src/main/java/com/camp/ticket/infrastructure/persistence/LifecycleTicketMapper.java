package com.camp.ticket.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface LifecycleTicketMapper {

    Map<String, Object> selectById(Long id);

    int insert(Map<String, Object> params);

    int updateStatus(Map<String, Object> params);

    List<Map<String, Object>> selectActionsByTicketId(Long ticketId);

    int insertAction(Map<String, Object> params);
}
