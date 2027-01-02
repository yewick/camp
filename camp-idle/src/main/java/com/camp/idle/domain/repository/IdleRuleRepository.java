package com.camp.idle.domain.repository;

import com.camp.idle.domain.model.IdleRule;

import java.util.List;
import java.util.Optional;

/** 闲置规则仓储出站端口。 */
public interface IdleRuleRepository {

    /** 全部规则，按 id 升序。 */
    List<IdleRule> findAll();

    /** 已启用规则，按 id 升序。 */
    List<IdleRule> findEnabled();

    Optional<IdleRule> findById(Long id);

    /** id 为空时插入并回填主键，否则整行更新。 */
    void save(IdleRule rule);

    void delete(Long id);
}
