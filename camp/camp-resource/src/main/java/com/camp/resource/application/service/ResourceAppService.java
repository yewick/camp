package com.camp.resource.application.service;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.repository.CloudResourceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 台账应用服务：列表查询与生命周期状态流转。 */
@Service
public class ResourceAppService {

    private final CloudResourceRepository repository;

    public ResourceAppService(CloudResourceRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<CloudResource> listAll() {
        return repository.findAll();
    }

    @Transactional
    public CloudResource transitStatus(Long id, String targetStatus) {
        CloudResource resource = repository.findAll().stream()
                .filter(r -> r.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("资源不存在: " + id));
        resource.transitTo(com.camp.resource.domain.model.ResourceStatus.valueOf(targetStatus));
        repository.save(resource);
        return resource;
    }
}
