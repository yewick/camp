package com.camp.idle.domain.repository;

import com.camp.idle.domain.model.IdleRecord;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 闲置判定记录仓储出站端口。 */
public interface IdleRecordRepository {

    /** 插入并返回回填 id 后的记录。 */
    IdleRecord save(IdleRecord record);

    Optional<IdleRecord> findById(Long id);

    /** 条件查询（均可空），按 id 倒序（最新判定在前）。 */
    List<IdleRecord> search(String accountId, String providerResourceId, LocalDate detectedOn);
}
