package com.camp.idle.application.service;

import com.camp.idle.domain.model.IdleRule;
import com.camp.idle.domain.repository.IdleRuleRepository;
import com.camp.shared.model.NotFoundException;
import com.camp.shared.port.ResourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 闲置规则管理：阈值的增删改与启停（热改即时生效，判定任务每轮从库读取启用规则）。 */
@Service
public class IdleRuleAppService {

    private static final Logger log = LoggerFactory.getLogger(IdleRuleAppService.class);

    private final IdleRuleRepository repository;

    public IdleRuleAppService(IdleRuleRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<IdleRule> list() {
        List<IdleRule> rules = repository.findAll();
        log.debug("[查询] 闲置规则列表 count={}", rules.size());
        return rules;
    }

    @Transactional(readOnly = true)
    public IdleRule getById(Long id) {
        IdleRule rule = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("闲置规则不存在: " + id));
        log.debug("[查询] 闲置规则详情 id={} name={}", id, rule.getName());
        return rule;
    }

    @Transactional
    public IdleRule create(String name, ResourceType resourceType, int consecutiveDays,
                           double cpuThresholdPercent, int connectionThreshold) {
        IdleRule rule = new IdleRule(null, name, resourceType, consecutiveDays,
                cpuThresholdPercent, connectionThreshold, true);
        repository.save(rule);
        log.info("[新增] 闲置规则 id={} name={} type={} days={} cpu={} conn={}",
                rule.getId(), name, resourceType, consecutiveDays, cpuThresholdPercent, connectionThreshold);
        return rule;
    }

    @Transactional
    public IdleRule update(Long id, String name, ResourceType resourceType, int consecutiveDays,
                           double cpuThresholdPercent, int connectionThreshold) {
        IdleRule rule = getById(id);
        rule.update(name, resourceType, consecutiveDays, cpuThresholdPercent, connectionThreshold);
        repository.save(rule);
        log.info("[修改] 闲置规则 id={} name={} type={} days={} cpu={} conn={}",
                id, name, resourceType, consecutiveDays, cpuThresholdPercent, connectionThreshold);
        return rule;
    }

    @Transactional
    public IdleRule toggle(Long id, boolean enabled) {
        IdleRule rule = getById(id);
        if (enabled) {
            rule.enable();
        } else {
            rule.disable();
        }
        repository.save(rule);
        log.info("[修改] 闲置规则启停 id={} enabled={}", id, enabled);
        return rule;
    }

    @Transactional
    public void delete(Long id) {
        IdleRule rule = getById(id);
        repository.delete(id);
        log.info("[删除] 闲置规则 id={} name={}", id, rule.getName());
    }
}
