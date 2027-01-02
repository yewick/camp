package com.camp.idle.infrastructure.web;

import com.camp.idle.application.service.IdleRuleAppService;
import com.camp.idle.domain.model.IdleRule;
import com.camp.shared.port.ResourceType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 闲置规则管理接口（阈值热改：修改后下一次判定即生效）。 */
@RestController
@RequestMapping("/api/idle/rules")
public class IdleRuleController {

    private final IdleRuleAppService ruleAppService;

    public IdleRuleController(IdleRuleAppService ruleAppService) {
        this.ruleAppService = ruleAppService;
    }

    @GetMapping
    public List<IdleRule> list() {
        return ruleAppService.list();
    }

    @GetMapping("/{id}")
    public IdleRule detail(@PathVariable Long id) {
        return ruleAppService.getById(id);
    }

    /** 新建规则：{"name":"ECS 低负载","resourceType":"ECS","consecutiveDays":3,"cpuThresholdPercent":5,"connectionThreshold":10}，resourceType 缺省适用全部。 */
    @PostMapping
    public IdleRule create(@RequestBody Map<String, Object> body) {
        return ruleAppService.create(
                (String) body.get("name"),
                resourceType(body.get("resourceType")),
                intValue(body, "consecutiveDays"),
                doubleValue(body, "cpuThresholdPercent"),
                intValue(body, "connectionThreshold"));
    }

    @PutMapping("/{id}")
    public IdleRule update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ruleAppService.update(id,
                (String) body.get("name"),
                resourceType(body.get("resourceType")),
                intValue(body, "consecutiveDays"),
                doubleValue(body, "cpuThresholdPercent"),
                intValue(body, "connectionThreshold"));
    }

    @PostMapping("/{id}/enable")
    public IdleRule enable(@PathVariable Long id) {
        return ruleAppService.toggle(id, true);
    }

    @PostMapping("/{id}/disable")
    public IdleRule disable(@PathVariable Long id) {
        return ruleAppService.toggle(id, false);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        ruleAppService.delete(id);
        return Map.of("deleted", id);
    }

    private ResourceType resourceType(Object value) {
        if (value == null || value.toString().isBlank() || "ALL".equals(value)) {
            return null;
        }
        return ResourceType.valueOf(value.toString());
    }

    private int intValue(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) throw new IllegalArgumentException(key + " 不能为空");
        return v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString());
    }

    private double doubleValue(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) throw new IllegalArgumentException(key + " 不能为空");
        return v instanceof Number n ? n.doubleValue() : Double.parseDouble(v.toString());
    }
}
