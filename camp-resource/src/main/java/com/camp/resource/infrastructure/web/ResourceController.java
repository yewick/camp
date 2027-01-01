package com.camp.resource.infrastructure.web;

import com.camp.resource.application.service.ResourceAppService;
import com.camp.resource.application.service.ResourceSyncAppService;
import com.camp.resource.domain.model.CloudResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    @GetMapping
    public List<CloudResource> list() {
        return resourceAppService.listAll();
    }

    @PostMapping("/sync/{accountId}")
    public Map<String, Object> sync(@PathVariable String accountId) {
        int count = syncAppService.syncAccount(accountId);
        return Map.of("accountId", accountId, "synced", count);
    }

    @PostMapping("/{id}/status")
    public CloudResource transit(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return resourceAppService.transitStatus(id, body.get("target"));
    }
}
