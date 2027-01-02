package com.camp.notification.application.service;

import com.camp.notification.application.port.MessageChannelPort;
import com.camp.notification.domain.model.NotifyMessage;
import com.camp.notification.domain.model.NotifyTemplate;
import com.camp.notification.domain.repository.NotifyMessageRepository;
import com.camp.notification.domain.repository.NotifyTemplateRepository;
import com.camp.shared.event.BudgetExceededEvent;
import com.camp.shared.event.IdleDetectedEvent;
import com.camp.shared.event.TicketApprovedEvent;
import com.camp.shared.event.TicketStatusChangedEvent;
import com.camp.shared.port.TicketType;
import com.camp.shared.model.Money;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationAppServiceTest {

    private final Map<String, NotifyTemplate> templates = new HashMap<>(Map.of(
            "IDLE_WARNING", new NotifyTemplate("IDLE_WARNING", "疑似闲置资源预警",
                    "资源 {resourceName}（{accountId}）连续 {days} 天低于阈值"),
            "BUDGET_EXCEEDED", new NotifyTemplate("BUDGET_EXCEEDED", "预算超支预警",
                    "项目 {project} 在 {month} 的费用 {actual} 已超过预算 {budget}。"),
            "TICKET_APPROVED", new NotifyTemplate("TICKET_APPROVED", "工单审批通过",
                    "您提交的工单 #{ticketId}（{type}，资源 {resourceId}）已由 {operator} 审批通过。{comment}"),
            "TICKET_REJECTED", new NotifyTemplate("TICKET_REJECTED", "工单被驳回",
                    "您提交的工单 #{ticketId}（{type}，资源 {resourceId}）被 {operator} 驳回。原因：{comment}"),
            "TICKET_EXECUTED", new NotifyTemplate("TICKET_EXECUTED", "工单已执行",
                    "您的工单 #{ticketId}（{type}，资源 {resourceId}）已执行完成：{result}。")));
    private final List<NotifyMessage> stored = new ArrayList<>();
    private final List<NotifyMessage> mailed = new ArrayList<>();
    private final List<String> channelsUsed = new ArrayList<>();

    private NotifyTemplateRepository templateRepo() {
        return new NotifyTemplateRepository() {
            public Optional<NotifyTemplate> findByCode(String code) { return Optional.ofNullable(templates.get(code)); }
            public List<NotifyTemplate> findAll() { return List.copyOf(templates.values()); }
            public void save(NotifyTemplate template) { templates.put(template.code(), template); }
            public void deleteByCode(String code) { templates.remove(code); }
        };
    }

    /** 内存消息仓储视图：只读 stored（IN_APP 渠道已写入），用于监听器的去重查询。 */
    private NotifyMessageRepository messageRepo() {
        return new NotifyMessageRepository() {
            public NotifyMessage save(NotifyMessage message) { return message; }
            public List<NotifyMessage> findByReceiver(String receiver) { return List.copyOf(stored); }
            public Optional<Instant> findLatestSentAt(String templateCode, String receiver, String refKey) {
                return stored.stream()
                        .filter(m -> m.templateCode().equals(templateCode)
                                && m.receiver().equals(receiver)
                                && java.util.Objects.equals(m.refKey(), refKey))
                        .max(Comparator.comparing(NotifyMessage::sentAt))
                        .map(NotifyMessage::sentAt);
            }
        };
    }

    private MessageChannelPort channel(String name) {
        return new MessageChannelPort() {
            public String channel() { return name; }
            public void deliver(NotifyMessage message) {
                channelsUsed.add(name);
                if ("IN_APP".equals(name)) stored.add(message);
                if ("MAIL".equals(name)) mailed.add(message);
            }
        };
    }

    private NotificationAppService service() {
        return new NotificationAppService(templateRepo(), List.of(channel("IN_APP"), channel("MAIL")));
    }

    private NotificationListener listener(int recheckDays) {
        return new NotificationListener(service(), messageRepo(), recheckDays);
    }

    private IdleDetectedEvent idleEvent(boolean newlyIdle) {
        return new IdleDetectedEvent("acc-finance-02", "lb-0k2j1h", "finance-slb", "chenyu",
                1L, "默认规则", 3, LocalDate.of(2027, 1, 2), newlyIdle);
    }

    @Test
    void rendersTemplateFromRepositoryAndDeliversInApp() {
        service().send("IDLE_WARNING", "chenyu", Map.of("resourceName", "finance-slb", "accountId", "acc-finance-02", "days", "3"));

        assertEquals(List.of("IN_APP"), channelsUsed);
        NotifyMessage msg = stored.get(0);
        assertEquals("疑似闲置资源预警", msg.title());
        assertEquals("资源 finance-slb（acc-finance-02）连续 3 天低于阈值", msg.content());
        assertEquals("chenyu", msg.receiver());
    }

    @Test
    void mailReceiverDeliversBothChannels() {
        service().send("IDLE_WARNING", "chenyu@example.com", Map.of("resourceName", "r", "accountId", "a", "days", "3"));

        assertEquals(2, channelsUsed.size());
        assertTrue(channelsUsed.containsAll(List.of("MAIL", "IN_APP")));
        assertEquals(1, mailed.size());
    }

    @Test
    void unknownTemplateThrows() {
        assertThrows(IllegalArgumentException.class, () -> service().send("NOT_EXIST", "chenyu", Map.of()));
        assertTrue(stored.isEmpty());
    }

    @Test
    void idleListenerRecordsRefKeyAndDeduplicates() {
        NotificationListener l = listener(7);

        // 1. 首次进入疑似闲置 → 发送，refKey 记录资源
        l.onIdleDetected(idleEvent(true));
        assertEquals(1, stored.size());
        assertEquals("acc-finance-02:lb-0k2j1h", stored.get(0).refKey());
        assertEquals("资源 finance-slb（acc-finance-02）连续 3 天低于阈值", stored.get(0).content());

        // 2. 同一次闲置持续命中 → 窗口内不重发
        l.onIdleDetected(idleEvent(false));
        assertEquals(1, stored.size());

        // 3. 超过复催窗口 → 复催一次
        NotifyMessage old = stored.remove(0);
        stored.add(new NotifyMessage(old.templateCode(), old.receiver(), old.title(), old.content(),
                old.channel(), old.refKey(), Instant.now().minus(java.time.Duration.ofDays(8))));
        l.onIdleDetected(idleEvent(false));
        assertEquals(2, stored.size());

        // 4. 恢复运行后再闲置（新事件）→ 立即重发，不受窗口限制
        l.onIdleDetected(idleEvent(true));
        assertEquals(3, stored.size());
    }

    @Test
    void recheckDisabledOnlyNotifiesOnNewEvent() {
        NotificationListener l = listener(0);
        l.onIdleDetected(idleEvent(true));
        stored.replaceAll(m -> new NotifyMessage(m.templateCode(), m.receiver(), m.title(), m.content(),
                m.channel(), m.refKey(), Instant.now().minus(java.time.Duration.ofDays(30))));
        l.onIdleDetected(idleEvent(false));
        assertEquals(1, stored.size());
        l.onIdleDetected(idleEvent(true));
        assertEquals(2, stored.size());
    }

    @Test
    void budgetListenerSendsWithProjectMonthRefKey() {
        NotificationListener l = listener(7);
        l.onBudgetExceeded(new BudgetExceededEvent("p1", "2027-01", Money.of("100.00"), Money.of("120.50"), "finance"));

        assertEquals(1, stored.size());
        NotifyMessage msg = stored.get(0);
        assertEquals("BUDGET_EXCEEDED", msg.templateCode());
        assertEquals("p1:2027-01", msg.refKey());
        assertEquals("项目 p1 在 2027-01 的费用 120.50 已超过预算 100.00。", msg.content());
    }

    @Test
    void budgetListenerDeduplicatesSameProjectAndMonth() {
        NotificationListener l = listener(7);
        l.onBudgetExceeded(new BudgetExceededEvent("p1", "2027-01", Money.of("100.00"), Money.of("120.50"), "finance"));
        // 导入后定时复核再次触发同一项目同月超支 → 不重发
        l.onBudgetExceeded(new BudgetExceededEvent("p1", "2027-01", Money.of("100.00"), Money.of("150.00"), "finance"));
        assertEquals(1, stored.size());
        // 其他项目或账期照常发送
        l.onBudgetExceeded(new BudgetExceededEvent("p1", "2027-02", Money.of("100.00"), Money.of("120.50"), "finance"));
        l.onBudgetExceeded(new BudgetExceededEvent("p2", "2027-01", Money.of("100.00"), Money.of("120.50"), "finance"));
        assertEquals(3, stored.size());
    }

    @Test
    void ticketApprovedListenerNotifiesApplicantOnce() {
        NotificationListener l = listener(7);
        TicketApprovedEvent event = new TicketApprovedEvent(12L, TicketType.RELEASE, "zhangwei", "i-1", "bob", "同意");
        l.onTicketApproved(event);
        l.onTicketApproved(event);

        assertEquals(1, stored.size());
        NotifyMessage msg = stored.get(0);
        assertEquals("TICKET_APPROVED", msg.templateCode());
        assertEquals("zhangwei", msg.receiver());
        assertEquals("12:APPROVED", msg.refKey());
        assertEquals("您提交的工单 #12（RELEASE，资源 i-1）已由 bob 审批通过。意见：同意", msg.content());
    }

    @Test
    void ticketStatusChangedListenerRendersRejectedAndExecuted() {
        NotificationListener l = listener(7);
        l.onTicketStatusChanged(new TicketStatusChangedEvent(13L, TicketType.APPLY, "APPLYING", "REJECTED",
                "alice", "i-2", "admin", "预算不足"));
        l.onTicketStatusChanged(new TicketStatusChangedEvent(13L, TicketType.APPLY, "APPLYING", "REJECTED",
                "alice", "i-2", "admin", "预算不足"));
        l.onTicketStatusChanged(new TicketStatusChangedEvent(14L, TicketType.RELEASE, "APPROVED", "RELEASED",
                "zhangwei", "i-1", "system", "释放完成 MOCK-RELEASE-1"));

        assertEquals(2, stored.size(), "同一节点重复事件去重");
        assertEquals("TICKET_REJECTED", stored.get(0).templateCode());
        assertEquals("您提交的工单 #13（APPLY，资源 i-2）被 admin 驳回。原因：预算不足", stored.get(0).content());
        assertEquals("TICKET_EXECUTED", stored.get(1).templateCode());
        assertEquals("您的工单 #14（RELEASE，资源 i-1）已执行完成：释放完成 MOCK-RELEASE-1。", stored.get(1).content());
    }
}
