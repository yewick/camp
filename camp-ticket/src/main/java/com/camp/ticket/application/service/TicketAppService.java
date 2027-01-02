package com.camp.ticket.application.service;

import com.camp.shared.event.TicketApprovedEvent;
import com.camp.shared.event.TicketStatusChangedEvent;
import com.camp.shared.model.NotFoundException;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudProviderPort.CloudActionReceipt;
import com.camp.shared.port.ResourceLifecyclePort;
import com.camp.shared.port.TicketType;
import com.camp.ticket.application.dto.TicketDetail;
import com.camp.ticket.application.port.TicketOperationIdempotencyPort;
import com.camp.ticket.application.port.TicketOperationIdempotencyPort.IdempotentResult;
import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.model.TicketFilter;
import com.camp.ticket.domain.model.TicketStatus;
import com.camp.ticket.domain.repository.LifecycleTicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * 工单应用服务：申请/编辑/删除/查询、审批（通过/驳回）、执行（开通/续费/释放）。
 * <ul>
 *   <li>审批通过：发布 {@link TicketApprovedEvent}，由 camp-resource 监听并把资源流转到 PENDING_CONFIRM；</li>
 *   <li>执行：按类型调用 {@link CloudProviderPort} 对应云侧动作（Mock）→ 推进资源状态 → 流水记录云侧回执；</li>
 *   <li>幂等：审批/驳回/执行以 {@code camp:ticket:{id}:{action}} 为幂等键（Redis SETNX + 结果缓存），
 *       重复提交直接返回首次结果，不再调用云 API 与状态流转；幂等占位、业务执行与结果缓存在同一事务内完成，
 *       业务失败时事务回滚并释放占位，修正后可重试。</li>
 * </ul>
 */
@Service
public class TicketAppService {

    private static final Logger log = LoggerFactory.getLogger(TicketAppService.class);
    private static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);
    private static final String IDEMPOTENCY_PREFIX = "camp:ticket:";

    private final LifecycleTicketRepository repository;
    private final ResourceLifecyclePort resourceLifecyclePort;
    private final CloudProviderPort cloudProviderPort;
    private final TicketOperationIdempotencyPort idempotencyPort;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    public TicketAppService(LifecycleTicketRepository repository, ResourceLifecyclePort resourceLifecyclePort,
                            CloudProviderPort cloudProviderPort, TicketOperationIdempotencyPort idempotencyPort,
                            ApplicationEventPublisher eventPublisher, TransactionTemplate transactionTemplate) {
        this.repository = repository;
        this.resourceLifecyclePort = resourceLifecyclePort;
        this.cloudProviderPort = cloudProviderPort;
        this.idempotencyPort = idempotencyPort;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
    }

    /** 申请工单。 */
    @Transactional
    public LifecycleTicket apply(TicketType type, String applicant, String resourceId, String reason) {
        LifecycleTicket ticket = new LifecycleTicket(type, applicant, resourceId, reason);
        repository.save(ticket);
        log.info("[新增] 工单申请 id={} type={} applicant={} resourceId={}",
                ticket.getId(), type, applicant, resourceId);
        return ticket;
    }

    /** 兼容骨架：默认 APPLY 类型。 */
    @Transactional
    public LifecycleTicket apply(String applicant, String resourceId) {
        return apply(TicketType.APPLY, applicant, resourceId, null);
    }

    /** 编辑工单（仅申请中允许修改原因）。 */
    @Transactional
    public LifecycleTicket update(Long id, String reason, TicketType type) {
        LifecycleTicket ticket = getOrThrow(id);
        ticket.update(reason, type);
        repository.save(ticket);
        log.info("[修改] 工单编辑 id={} reason={}", id, reason);
        return ticket;
    }

    @Transactional
    public void delete(Long id) {
        LifecycleTicket ticket = getOrThrow(id);
        if (ticket.getStatus() != TicketStatus.REJECTED) {
            throw new IllegalStateException("工单 " + id + " 当前状态 " + ticket.getStatus() + "，仅驳回的工单可以删除");
        }
        repository.delete(id);
        log.info("[删除] 工单删除 id={} type={} applicant={}", id, ticket.getType(), ticket.getApplicant());
    }

    @Transactional(readOnly = true)
    public List<LifecycleTicket> list(TicketFilter filter) {
        List<LifecycleTicket> tickets = repository.search(filter);
        log.debug("[查询] 工单列表 filter={} count={}", filter, tickets.size());
        return tickets;
    }

    @Transactional(readOnly = true)
    public LifecycleTicket getById(Long id) {
        LifecycleTicket ticket = getOrThrow(id);
        log.debug("[查询] 工单详情 id={} status={} actions={}", id, ticket.getStatus(), ticket.getActions().size());
        return ticket;
    }

    @Transactional(readOnly = true)
    public TicketDetail detail(Long id) {
        return TicketDetail.from(getOrThrow(id));
    }

    /** 审批通过（幂等）：APPLYING → APPROVED，发布 TicketApprovedEvent，资源流转到 PENDING_CONFIRM。 */
    public LifecycleTicket approve(Long id, String operator, String comment) {
        return idempotent(id, "approve", () -> {
            LifecycleTicket ticket = getOrThrow(id);
            ticket.approve(operator, comment);
            repository.save(ticket);
            log.info("[修改] 工单审批通过 id={} type={} operator={} status={}",
                    id, ticket.getType(), operator, ticket.getStatus());
            eventPublisher.publishEvent(new TicketApprovedEvent(ticket.getId(), ticket.getType(),
                    ticket.getApplicant(), ticket.getResourceId(), operator, comment));
            return ticket;
        });
    }

    /** 审批驳回（幂等）：APPLYING → REJECTED。 */
    public LifecycleTicket reject(Long id, String operator, String comment) {
        return idempotent(id, "reject", () -> {
            LifecycleTicket ticket = getOrThrow(id);
            ticket.reject(operator, comment);
            repository.save(ticket);
            log.info("[修改] 工单审批驳回 id={} type={} operator={} status={}",
                    id, ticket.getType(), operator, ticket.getStatus());
            eventPublisher.publishEvent(new TicketStatusChangedEvent(ticket.getId(), ticket.getType(),
                    TicketStatus.APPLYING.name(), TicketStatus.REJECTED.name(),
                    ticket.getApplicant(), ticket.getResourceId(), operator, comment));
            return ticket;
        });
    }

    /** 执行工单（幂等）：按类型调用云侧开通/续费/释放并推进资源状态。 */
    public LifecycleTicket execute(Long id, String operator) {
        return idempotent(id, "execute", () -> {
            LifecycleTicket ticket = getOrThrow(id);
            ticket.requireExecutable();
            CloudProviderPort.ActionType action = switch (ticket.getType()) {
                case APPLY, PROVISION -> CloudProviderPort.ActionType.PROVISION;
                case RENEW -> CloudProviderPort.ActionType.RENEW;
                case RELEASE -> CloudProviderPort.ActionType.RELEASE;
            };
            CloudActionReceipt receipt = cloudProviderPort.executeResourceLifecycle(ticket.getResourceId(), action);
            log.info("[操作] 云侧动作已执行 ticketId={} type={} resourceId={} action={} receipt={}",
                    id, ticket.getType(), ticket.getResourceId(), action, receipt.externalRef());

            boolean resourceChanged = switch (action) {
                case PROVISION -> resourceLifecyclePort.markPendingConfirm(ticket.getResourceId());
                case RENEW -> resourceLifecyclePort.extendExpire(ticket.getResourceId());
                case RELEASE -> resourceLifecyclePort.markReleased(ticket.getResourceId());
            };
            TicketStatus from = ticket.getStatus();
            ticket.complete(receipt.externalRef());
            repository.save(ticket);
            log.info("[修改] 工单执行完成 id={} type={} operator={} {} -> {} resourceChanged={}",
                    id, ticket.getType(), operator, from, ticket.getStatus(), resourceChanged);
            eventPublisher.publishEvent(new TicketStatusChangedEvent(ticket.getId(), ticket.getType(),
                    from.name(), ticket.getStatus().name(), ticket.getApplicant(), ticket.getResourceId(),
                    operator, ticket.getActions().get(ticket.getActions().size() - 1).comment()));
            return ticket;
        });
    }

    private LifecycleTicket idempotent(Long id, String action, Supplier<LifecycleTicket> supplier) {
        String key = IDEMPOTENCY_PREFIX + id + ":" + action;
        LifecycleTicket result = transactionTemplate.execute(status -> {
            IdempotentResult<LifecycleTicket> outcome =
                    idempotencyPort.executeOnce(key, IDEMPOTENCY_TTL, supplier, LifecycleTicket.class);
            if (outcome.replayed()) {
                if (outcome.result() == null) {
                    throw new IllegalStateException("工单 " + id + " 的 " + action + " 操作正在处理中，请稍后重试");
                }
                log.info("[幂等] 工单 {} 重复提交，返回首次结果 id={} status={} key={}",
                        action, id, outcome.result().getStatus(), key);
            }
            return outcome.result();
        });
        return result;
    }

    private LifecycleTicket getOrThrow(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("工单不存在: " + id));
    }
}
