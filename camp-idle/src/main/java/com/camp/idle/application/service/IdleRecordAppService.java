package com.camp.idle.application.service;

import com.camp.idle.domain.model.IdleRecord;
import com.camp.idle.domain.repository.IdleRecordRepository;
import com.camp.shared.model.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** 闲置记录查询。 */
@Service
public class IdleRecordAppService {

    private static final Logger log = LoggerFactory.getLogger(IdleRecordAppService.class);

    private final IdleRecordRepository repository;

    public IdleRecordAppService(IdleRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<IdleRecord> search(String accountId, String providerResourceId, LocalDate detectedOn) {
        List<IdleRecord> records = repository.search(accountId, providerResourceId, detectedOn);
        log.debug("[查询] 闲置记录 account={} providerId={} detectedOn={} count={}",
                accountId, providerResourceId, detectedOn, records.size());
        return records;
    }

    @Transactional(readOnly = true)
    public IdleRecord getById(Long id) {
        IdleRecord record = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("闲置记录不存在: " + id));
        log.debug("[查询] 闲置记录详情 id={} providerId={}", id, record.providerResourceId());
        return record;
    }
}
