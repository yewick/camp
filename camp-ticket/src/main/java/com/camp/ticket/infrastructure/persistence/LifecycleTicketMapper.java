package com.camp.ticket.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface LifecycleTicketMapper {

    Map<String, Object> selectById(Long id);

    /** 列表查询（动态 SQL：status / type / applicant / resource_id）。 */
    List<Map<String, Object>> search(Map<String, Object> params);

    int insert(Map<String, Object> params);

    int update(Map<String, Object> params);

    int deleteById(Long id);

    List<Map<String, Object>> selectActionsByTicketId(Long ticketId);


    int insertAction(Map<String, Object> params);

    int deleteActionsByTicketId(Long ticketId);
}
