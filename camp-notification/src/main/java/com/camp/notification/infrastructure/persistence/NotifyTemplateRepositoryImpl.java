package com.camp.notification.infrastructure.persistence;

import com.camp.notification.domain.model.NotifyTemplate;
import com.camp.notification.domain.repository.NotifyTemplateRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class NotifyTemplateRepositoryImpl implements NotifyTemplateRepository {

    private final NotifyTemplateMapper mapper;

    public NotifyTemplateRepositoryImpl(NotifyTemplateMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<NotifyTemplate> findByCode(String code) {
        return Optional.ofNullable(mapper.selectByCode(code)).map(this::toDomain);
    }

    @Override
    public List<NotifyTemplate> findAll() {
        return mapper.selectAll().stream().map(this::toDomain).toList();
    }

    @Override
    public void save(NotifyTemplate template) {
        mapper.upsert(Map.of("code", template.code(), "title", template.title(), "body", template.body()));
    }

    @Override
    public void deleteByCode(String code) {
        mapper.deleteByCode(code);
    }

    private NotifyTemplate toDomain(Map<String, Object> row) {
        return new NotifyTemplate((String) row.get("code"), (String) row.get("title"), (String) row.get("body"));
    }
}
