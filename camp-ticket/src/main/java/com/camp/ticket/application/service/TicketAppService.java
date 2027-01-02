package com.camp.ticket.application.service;

import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.repository.LifecycleTicketRepository;
import com.camp.shared.model.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 工单应用服务（骨架）：创建与审批操作的用例编排，M5 补全持久化。 */
@Service
public class TicketAppService {

    private static final Logger log = LoggerFactory.getLogger(TicketAppService.class);

    private final LifecycleTicketRepository repository;

    public TicketAppService(LifecycleTicketRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public LifecycleTicket apply(String applicant, String resourceId) {
        LifecycleTicket ticket = new LifecycleTicket(applicant, resourceId);
        repository.save(ticket);
        log.info("[新增] 工单创建 id={} applicant={} resourceId={}", ticket.getId(), applicant, resourceId);
        return ticket;
    }

    @Transactional
    public LifecycleTicket approve(Long id, String operator, String comment) {
        LifecycleTicket ticket = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("工单不存在: " + id));
        ticket.approve(operator, comment);
        repository.save(ticket);
        log.info("[修改] 工单审批 id={} operator={} status={}", id, operator, ticket.getStatus());
        return ticket;
    }
}
