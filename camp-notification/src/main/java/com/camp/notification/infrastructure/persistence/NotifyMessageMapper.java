package com.camp.notification.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Map;

@Mapper
public interface NotifyMessageMapper {

    int insert(Map<String, Object> params);

    List<Map<String, Object>> selectByReceiver(Map<String, Object> params);

    Map<String, Object> selectLatestSentAt(Map<String, Object> params);
}
