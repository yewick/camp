package com.camp.idle.application.service;

import com.camp.idle.application.port.IdleJobLockPort;
import com.camp.idle.domain.model.DailyMetric;
import com.camp.idle.domain.model.IdleRecord;
import com.camp.idle.domain.model.IdleRule;
import com.camp.idle.domain.repository.IdleRecordRepository;
import com.camp.idle.domain.repository.IdleRuleRepository;
import com.camp.idle.domain.service.IdleDetectionService;
import com.camp.shared.event.IdleDetectedEvent;
import com.camp.shared.port.IdleMetricsPort;
import com.camp.shared.port.ResourceStatusPort;
import com.camp.shared.port.ResourceStatusPort.ResourceBrief;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/**
 * 闲置判定编排：拉指标 → 规则引擎 → 保存闲置记录 → 标记资源疑似闲置 → 发布 IdleDetectedEvent。
 * 每轮从库读取启用规则，规则阈值修改后下一次判定即生效。
 */
@Service
public class IdleDetectionAppService {

    private static final Logger log = LoggerFactory.getLogger(IdleDetectionAppService.class);
    private static final String LOCK_KEY = "camp:idle:detect";
    private static final Duration LOCK_TTL = Duration.ofMinutes(5);

    private final IdleRuleRepository ruleRepository;
    private final IdleRecordRepository recordRepository;
    private final IdleDetectionService detectionService;
    private final IdleMetricsPort metricsPort;
    private final ResourceStatusPort resourceStatusPort;
    private final IdleJobLockPort lockPort;
    private final ApplicationEventPublisher eventPublisher;

    public IdleDetectionAppService(IdleRuleRepository ruleRepository, IdleRecordRepository recordRepository,
                                   IdleDetectionService detectionService, IdleMetricsPort metricsPort,
                                   ResourceStatusPort resourceStatusPort, IdleJobLockPort lockPort,
                                   ApplicationEventPublisher eventPublisher) {
        this.ruleRepository = ruleRepository;
        this.recordRepository = recordRepository;
        this.detectionService = detectionService;
        this.metricsPort = metricsPort;
        this.resourceStatusPort = resourceStatusPort;
        this.lockPort = lockPort;
        this.eventPublisher = eventPublisher;
    }

    /** 全量判定一轮，返回摘要；若已有判定在执行则返回 skipped=true。 */
    public DetectionSummary detectAll() {
        DetectionSummary[] summary = {DetectionSummary.ofSkipped()};
        boolean ran = lockPort.tryRun(LOCK_KEY, LOCK_TTL, () -> {
            summary[0] = doDetect();
            return summary[0].idle();
        });
        if (!ran) {
            log.warn("[闲置判定] 已有判定任务在执行，跳过本轮 key={}", LOCK_KEY);
        }
        return summary[0];
    }

    private DetectionSummary doDetect() {
        List<IdleRule> rules = ruleRepository.findEnabled();
        if (rules.isEmpty()) {
            log.debug("[闲置判定] 无启用规则，跳过");
            return DetectionSummary.ofEmpty();
        }
        List<ResourceBrief> resources = resourceStatusPort.listActiveResources();
        LocalDate today = LocalDate.now();
        int idle = 0;
        for (ResourceBrief resource : resources) {
            try {
                if (detectOne(resource, rules, today)) {
                    idle++;
                }
            } catch (Exception e) {
                log.error("[闲置判定] 单资源判定失败 account={} providerId={}",
                        resource.accountId(), resource.providerResourceId(), e);
            }
        }
        log.info("[闲置判定] 判定完成 scanned={} idle={} rules={}", resources.size(), idle, rules.size());
        return new DetectionSummary(resources.size(), idle, false);
    }

    private boolean detectOne(ResourceBrief resource, List<IdleRule> rules, LocalDate today) {
        IdleRule rule = rules.stream()
                .filter(r -> r.appliesTo(resource.resourceType()))
                .findFirst()
                .orElse(null);
        if (rule == null) {
            return false;
        }
        List<DailyMetric> metrics = metricsPort
                .fetchMetrics(resource.accountId(), resource.providerResourceId(), rule.getConsecutiveDays())
                .stream()
                .map(s -> new DailyMetric(s.date(), s.avgCpuPercent(), s.avgConnections()))
                .toList();
        if (!detectionService.isIdle(rule, metrics)) {
            log.debug("[闲置判定] 未命中 account={} providerId={} rule={}",
                    resource.accountId(), resource.providerResourceId(), rule.getName());
            return false;
        }
        IdleRecord record = new IdleRecord(null, rule.getId(), rule.getName(),
                resource.accountId(), resource.providerResourceId(), resource.name(),
                rule, metrics, today);
        record = recordRepository.save(record);
        boolean transitioned = resourceStatusPort.markSuspectedIdle(
                resource.accountId(), resource.providerResourceId());
        log.info("[闲置判定] 命中疑似闲置 recordId={} account={} providerId={} name={} rule={} statusTransition={}",
                record.id(), resource.accountId(), resource.providerResourceId(), resource.name(),
                rule.getName(), transitioned);
        eventPublisher.publishEvent(new IdleDetectedEvent(
                resource.accountId(), resource.providerResourceId(), resource.name(), resource.owner(),
                rule.getId(), rule.getName(), rule.getConsecutiveDays(), today, transitioned));
        return true;
    }

    /** 判定摘要：scanned 扫描数、idle 命中数、skipped 是否因锁占用跳过。 */
    public record DetectionSummary(int scanned, int idle, boolean skipped) {
        public static DetectionSummary ofSkipped() { return new DetectionSummary(0, 0, true); }
        public static DetectionSummary ofEmpty() { return new DetectionSummary(0, 0, false); }
    }
}
