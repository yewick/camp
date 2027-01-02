package com.camp.notification.domain.repository;

import com.camp.notification.domain.model.NotifyTemplate;

import java.util.List;
import java.util.Optional;

/** 消息模板仓储出站端口：模板落库可热改。 */
public interface NotifyTemplateRepository {

    Optional<NotifyTemplate> findByCode(String code);

    List<NotifyTemplate> findAll();

    /** 按编码 upsert。 */
    void save(NotifyTemplate template);

    void deleteByCode(String code);
}
