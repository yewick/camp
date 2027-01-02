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
import com.camp.shared.port.IdleMetricsPort.DailyMetricSnapshot;
import com.camp.shared.port.ResourceStatusPort;
import com.camp.shared.port.ResourceStatusPort.ResourceBrief;
import com.camp.shared.port.ResourceType;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdleDetectionAppServiceTest {

    private final List<IdleRecord> savedRecords = new ArrayList<>();
    private final List<String> statusCalls = new ArrayList<>();
    private final List<Object> events = new ArrayList<>();
    private List<IdleRule> rules = new ArrayList<>();
    private List<ResourceBrief> resources = new ArrayList<>();
    private IdleMetricsPort metricsPort = (a, p, d) -> List.of();
    private boolean lockFree = true;
    private boolean transitionOnMark = true;

    private IdleDetectionAppService service() {
        IdleRuleRepository ruleRepo = new IdleRuleRepository() {
            public List<IdleRule> findAll() { return rules; }
            public List<IdleRule> findEnabled() { return rules; }
            public Optional<IdleRule> findById(Long id) { return Optional.empty(); }
            public void save(IdleRule rule) { }
            public void delete(Long id) { }
        };
        IdleRecordRepository recordRepo = new IdleRecordRepository() {
            public IdleRecord save(IdleRecord record) {
                IdleRecord withId = new IdleRecord((long) savedRecords.size() + 1, record.ruleId(), record.ruleName(),
                        record.accountId(), record.providerResourceId(), record.resourceName(),
                        record.matchedRule(), record.metricsSnapshot(), record.detectedOn());
                savedRecords.add(withId);
                return withId;
            }
            public Optional<IdleRecord> findById(Long id) { return Optional.empty(); }
            public List<IdleRecord> search(String a, String p, LocalDate d) { return List.of(); }
        };
        ResourceStatusPort statusPort = new ResourceStatusPort() {
            public List<ResourceBrief> listActiveResources() { return resources; }
            public boolean markSuspectedIdle(String accountId, String providerResourceId) {
                statusCalls.add(accountId + "/" + providerResourceId);
                return transitionOnMark;
            }
        };
        IdleJobLockPort lock = (key, ttl, task) -> {
            if (!lockFree) return false;
            task.get();
            return true;
        };
        ApplicationEventPublisher publisher = events::add;
        return new IdleDetectionAppService(ruleRepo, recordRepo, new IdleDetectionService(),
                metricsPort, statusPort, lock, publisher);
    }

    private List<DailyMetricSnapshot> days(double cpu, int conn, int n) {
        LocalDate today = LocalDate.of(2027, 1, 2);
        return IntStream.range(0, n)
                .mapToObj(i -> new DailyMetricSnapshot(today.minusDays(i + 1), cpu, conn))
                .toList();
    }

    @Test
    void hitSavesRecordMarksStatusAndPublishesEvent() {
        rules = List.of(new IdleRule(1L, "默认规则", null, 3, 5.0, 10, true));
        resources = List.of(new ResourceBrief("acc-finance-02", "lb-0k2j1h", "finance-slb",
                ResourceType.SLB, "chenyu"));
        metricsPort = (a, p, d) -> days(1.0, 2, 3);

        var summary = service().detectAll();

        assertEquals(1, summary.scanned());
        assertEquals(1, summary.idle());
        assertFalse(summary.skipped());
        assertEquals(1, savedRecords.size());
        IdleRecord record = savedRecords.get(0);
        assertEquals("finance-slb", record.resourceName());
        assertEquals("默认规则", record.ruleName());
        assertEquals(3, record.metricsSnapshot().size());
        assertEquals(List.of("acc-finance-02/lb-0k2j1h"), statusCalls);
        assertEquals(1, events.size());
        IdleDetectedEvent event = (IdleDetectedEvent) events.get(0);
        assertEquals("chenyu", event.owner());
        assertEquals(3, event.consecutiveDays());
        assertTrue(event.newlyIdle());
    }

    @Test
    void sustainedIdleEventCarriesNewlyIdleFalse() {
        rules = List.of(new IdleRule(1L, "默认规则", null, 3, 5.0, 10, true));
        resources = List.of(new ResourceBrief("acc-finance-02", "lb-0k2j1h", "finance-slb",
                ResourceType.SLB, "chenyu"));
        metricsPort = (a, p, d) -> days(1.0, 2, 3);
        transitionOnMark = false;

        var summary = service().detectAll();

        assertEquals(1, summary.idle());
        IdleDetectedEvent event = (IdleDetectedEvent) events.get(0);
        assertFalse(event.newlyIdle());
    }

    @Test
    void notIdleWhenLoadHigh() {
        rules = List.of(new IdleRule(1L, "默认规则", null, 3, 5.0, 10, true));
        resources = List.of(new ResourceBrief("acc-prod-01", "i-0a1b2c3d", "order-service-ecs",
                ResourceType.ECS, "zhangwei"));
        metricsPort = (a, p, d) -> days(40.0, 200, 3);

        var summary = service().detectAll();

        assertEquals(1, summary.scanned());
        assertEquals(0, summary.idle());
        assertTrue(savedRecords.isEmpty());
        assertTrue(statusCalls.isEmpty());
        assertTrue(events.isEmpty());
    }

    @Test
    void ruleMatchedByResourceTypeAndInsufficientHistoryNotIdle() {
        rules = List.of(new IdleRule(1L, "ECS 规则", ResourceType.ECS, 3, 5.0, 10, true));
        resources = List.of(
                new ResourceBrief("acc-finance-02", "lb-0k2j1h", "finance-slb", ResourceType.SLB, "chenyu"),
                new ResourceBrief("acc-prod-01", "i-0a1b2c3d", "order-service-ecs", ResourceType.ECS, "zhangwei"));
        // ECS 只有 2 天指标，不足规则要求的 3 天 → 不判闲置；SLB 无匹配规则 → 跳过
        metricsPort = (a, p, d) -> p.equals("i-0a1b2c3d") ? days(1.0, 1, 2) : days(1.0, 1, 3);

        var summary = service().detectAll();

        assertEquals(2, summary.scanned());
        assertEquals(0, summary.idle());
        assertTrue(savedRecords.isEmpty());
    }

    @Test
    void noRulesMeansNothingScanned() {
        rules = List.of();
        resources = List.of(new ResourceBrief("acc-prod-01", "i-0a1b2c3d", "order-service-ecs",
                ResourceType.ECS, "zhangwei"));

        var summary = service().detectAll();

        assertEquals(0, summary.scanned());
        assertEquals(0, summary.idle());
    }

    @Test
    void skippedWhenLockOccupied() {
        rules = List.of(new IdleRule(1L, "默认规则", null, 3, 5.0, 10, true));
        resources = List.of(new ResourceBrief("acc-finance-02", "lb-0k2j1h", "finance-slb",
                ResourceType.SLB, "chenyu"));
        lockFree = false;

        var summary = service().detectAll();

        assertTrue(summary.skipped());
        assertTrue(savedRecords.isEmpty());
    }

    @Test
    void engineStillTreatsMetricsViaDomainModel() {
        // 规则引擎对转换后的 DailyMetric 生效
        IdleRule rule = new IdleRule(3, 5.0, 10);
        List<DailyMetric> metrics = days(1.0, 1, 3).stream()
                .map(s -> new DailyMetric(s.date(), s.avgCpuPercent(), s.avgConnections()))
                .toList();
        assertTrue(new IdleDetectionService().isIdle(rule, metrics));
    }
}
