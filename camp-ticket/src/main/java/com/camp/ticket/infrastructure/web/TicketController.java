package com.camp.ticket.infrastructure.web;

import com.camp.shared.port.TicketType;
import com.camp.ticket.application.dto.TicketDetail;
import com.camp.ticket.application.service.TicketAppService;
import com.camp.ticket.domain.model.LifecycleTicket;
import com.camp.ticket.domain.model.TicketFilter;
import com.camp.ticket.domain.model.TicketStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 生命周期工单接口：申请 / 编辑 / 删除 / 列表 / 详情时间线 / 审批（通过、驳回）/ 执行（开通、续费、释放）。
 */
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketAppService ticketAppService;

    public TicketController(TicketAppService ticketAppService) {
        this.ticketAppService = ticketAppService;
    }

    /** 列表：/api/tickets?status=APPLYING&type=RELEASE&applicant=zhangwei&resourceId=i-0a1b2c3d */
    @GetMapping
    public List<LifecycleTicket> list(@RequestParam(required = false) TicketStatus status,
                                      @RequestParam(required = false) TicketType type,
                                      @RequestParam(required = false) String applicant,
                                      @RequestParam(required = false) String resourceId) {
        return ticketAppService.list(new TicketFilter(status, type, applicant, resourceId));
    }

    /** 工单详情：含申请→审批→开通→续费/释放全流程时间线。 */
    @GetMapping("/{id}")
    public TicketDetail detail(@PathVariable Long id) {
        return ticketAppService.detail(id);
    }

    /** 申请工单：{"type":"RELEASE","applicant":"zhangwei","resourceId":"i-0a1b2c3d","reason":"业务下线"} */
    @PostMapping
    public LifecycleTicket apply(@RequestBody Map<String, String> body) {
        TicketType type = body.get("type") == null || body.get("type").isBlank()
                ? TicketType.APPLY : TicketType.valueOf(body.get("type"));
        return ticketAppService.apply(type, body.get("applicant"), body.get("resourceId"), body.get("reason"));
    }

    /** 编辑工单（仅申请中可改原因）。 */
    @PutMapping("/{id}")
    public LifecycleTicket update(@PathVariable Long id, @RequestBody Map<String, String> body) {
        TicketType type = body.get("type") == null || body.get("type").isBlank()
                ? null : TicketType.valueOf(body.get("type"));
        return ticketAppService.update(id, body.get("reason"), type);
    }

    /** 删除工单（仅驳回的工单可删除）。 */
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        ticketAppService.delete(id);
        return Map.of("deleted", id);
    }

    /** 审批通过（幂等）：{"operator":"bob","comment":"同意"}，资源流转到 PENDING_CONFIRM。 */
    @PostMapping("/{id}/approve")
    public LifecycleTicket approve(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ticketAppService.approve(id, body.get("operator"), body.get("comment"));
    }

    /** 审批驳回（幂等）。 */
    @PostMapping("/{id}/reject")
    public LifecycleTicket reject(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ticketAppService.reject(id, body.get("operator"), body.get("comment"));
    }

    /** 执行工单（幂等）：按类型调用云侧开通/续费/释放。 */
    @PostMapping("/{id}/execute")
    public LifecycleTicket execute(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String operator = body == null ? null : body.get("operator");
        return ticketAppService.execute(id, operator);
    }
}
