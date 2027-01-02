package com.camp.notification.infrastructure.persistence;

import com.camp.notification.domain.model.NotifyMessage;
import com.camp.notification.domain.repository.NotifyMessageRepository;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class NotifyMessageRepositoryImpl implements NotifyMessageRepository {

    private final NotifyMessageMapper mapper;

    public NotifyMessageRepositoryImpl(NotifyMessageMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public NotifyMessage save(NotifyMessage message) {
        Map<String, Object> params = new HashMap<>();
        params.put("templateCode", message.templateCode());
        params.put("receiver", message.receiver());
        params.put("title", message.title());
        params.put("content", message.content());
        params.put("channel", message.channel());
        params.put("refKey", message.refKey());
        params.put("sentAt", Timestamp.from(message.sentAt()));
        mapper.insert(params);
        return message;
    }

    @Override
    public List<NotifyMessage> findByReceiver(String receiver) {
        Map<String, Object> params = new HashMap<>();
        params.put("receiver", receiver);
        return mapper.selectByReceiver(params).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Instant> findLatestSentAt(String templateCode, String receiver, String refKey) {
        if (receiver == null || refKey == null) {
            return Optional.empty();
        }
        Map<String, Object> params = new HashMap<>();
        params.put("templateCode", templateCode);
        params.put("receiver", receiver);
        params.put("refKey", refKey);
        Map<String, Object> row = mapper.selectLatestSentAt(params);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(toInstant(row.get("latest_sent_at")));
    }

    private NotifyMessage toDomain(Map<String, Object> row) {
        Instant instant = toInstant(row.get("sent_at"));
        return new NotifyMessage((String) row.get("template_code"), (String) row.get("receiver"),
                (String) row.get("title"), (String) row.get("content"),
                (String) row.get("channel"), (String) row.get("ref_key"),
                instant == null ? Instant.now() : instant);
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof LocalDateTime ldt) return ldt.atZone(ZoneId.systemDefault()).toInstant();
        if (value instanceof Instant i) return i;
        return Timestamp.valueOf(value.toString()).toInstant();
    }
}
