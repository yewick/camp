package com.camp.resource.domain.repository;

import com.camp.resource.domain.model.CloudResource;

import java.util.List;
import java.util.Optional;

/** 仓储出站端口。实现须保证按 (accountId, providerResourceId) 幂等 upsert。 */
public interface CloudResourceRepository {

    Optional<CloudResource> findByAccountAndProviderId(String accountId, String providerResourceId);

    List<CloudResource> findAll();

    void save(CloudResource resource);
}
