package com.camp.resource.infrastructure.web;

import com.camp.resource.application.service.ResourceAppService;
import com.camp.resource.application.service.ResourceSyncAppService;
import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;
import com.camp.shared.model.Money;
import com.camp.shared.port.ResourceType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 入站适配器：REST API。 */
@RestController
@RequestMapping("/api/resources")
public class ResourceController {

    private final ResourceAppService resourceAppService;
    private final ResourceSyncAppService syncAppService;

    public ResourceController(ResourceAppService resourceAppService, ResourceSyncAppService syncAppService) {
        this.resourceAppService = resourceAppService;
        this.syncAppService = syncAppService;
    }

    /** 多维筛选 + 分页：/api/resources?project=p1&type=ECS&tagKey=env&tagValue=prod&page=1&size=20 */
    @GetMapping
    public PageResult<CloudResource> list(@RequestParam(required = false) String accountId,
                                          @RequestParam(required = false) String project,
                                          @RequestParam(required = false) String environment,
                                          @RequestParam(required = false) ResourceType type,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String tagKey,
                                          @RequestParam(required = false) String tagValue,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        ResourceFilter filter = new ResourceFilter(accountId, project, environment, type, status, tagKey, tagValue, keyword);
        return resourceAppService.search(filter, page, size);
    }

    @GetMapping("/{id}")
    public CloudResource detail(@PathVariable Long id) {
        return resourceAppService.getById(id);
    }

    /** 手工登记资源。 */
    @PostMapping
    public CloudResource register(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        Map<String, String> tags = (Map<String, String>) body.get("tags");
        return resourceAppService.register(
                (String) body.get("accountId"), (String) body.get("providerResourceId"),
                (String) body.get("name"), ResourceType.valueOf((String) body.get("resourceType")),
                (String) body.get("region"), (String) body.get("spec"),
                body.get("monthlyCost") == null ? Money.ZERO : Money.of(body.get("monthlyCost").toString()),
                body.get("expireDate") == null ? null : LocalDate.parse((String) body.get("expireDate")),
                (String) body.get("project"), (String) body.get("environment"), (String) body.get("owner"), tags);
    }

    /** 编辑资源（负责人 / 项目 / 环境 / 标签 / 规格）。 */
    @PutMapping("/{id}")
    public CloudResource edit(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        Map<String, String> tags = (Map<String, String>) body.get("tags");
        return resourceAppService.edit(id,
                (String) body.get("project"), (String) body.get("environment"), (String) body.get("owner"),
                (String) body.get("name"), (String) body.get("region"), (String) body.get("spec"),
                body.get("monthlyCost") == null ? null : Money.of(body.get("monthlyCost").toString()),
                body.get("expireDate") == null ? null : LocalDate.parse((String) body.get("expireDate")), tags);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        resourceAppService.delete(id);
        return Map.of("deleted", id);
    }

    @PostMapping("/sync/{accountId}")
    public Map<String, Object> sync(@PathVariable String accountId) {
        int count = syncAppService.syncAccount(accountId);
        return Map.of("accountId", accountId, "synced", count, "skipped", count < 0);
    }

    /** 手动触发到期提醒（定时任务同入口）。 */
    @PostMapping("/remind-expiring")
    public Map<String, Object> remindExpiring() {
        return Map.of("reminded", resourceAppService.remindExpiring());
    }

    @PostMapping("/{id}/status")
    public CloudResource transit(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return resourceAppService.transitStatus(id, body.get("target"));
    }

    /** 给资源打标签（同 key 覆盖）：POST /api/resources/{id}/tags {"key":"env","value":"prod"} */
    @PostMapping("/{id}/tags")
    public CloudResource putTag(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return resourceAppService.putTag(id, body.get("key"), body.get("value"));
    }

    /** 移除标签：DELETE /api/resources/{id}/tags/{key} */
    @DeleteMapping("/{id}/tags/{key}")
    public CloudResource removeTag(@PathVariable Long id, @PathVariable String key) {
        return resourceAppService.removeTag(id, key);
    }

    /** 标签统计：key -> 出现次数 */
    @GetMapping("/tags/stats")
    public Map<String, Long> tagKeyStats() {
        return resourceAppService.tagKeyStats();
    }

    /** 标签统计：key -> value -> 出现次数 */
    @GetMapping("/tags/stats-by-value")
    public Map<String, Map<String, Long>> tagKeyValueStats() {
        return resourceAppService.tagKeyValueStats();
    }
}
