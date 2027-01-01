package com.camp.resource.domain.repository;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.PageResult;
import com.camp.resource.domain.model.ResourceFilter;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 仓储出站端口。实现须保证按 (accountId, providerResourceId) 幂等 upsert。 */
public interface CloudResourceRepository {

    Optional<CloudResource> findByAccountAndProviderId(String accountId, String providerResourceId);

    Optional<CloudResource> findById(Long id);

    List<CloudResource> findAll();

    /** 多维筛选 + 分页。filter 为空时返回全部。 */
    PageResult<CloudResource> search(ResourceFilter filter, int page, int size);

    /** 临期资源：expireDate 落在 [today, today + days] 内且未释放。 */
    List<CloudResource> findExpiring(LocalDate today, int days);

    void save(CloudResource resource);

    void delete(CloudResource resource);
}
