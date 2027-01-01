package com.camp.ticket.infrastructure.web;

import com.camp.ticket.application.service.TicketAppService;
import com.camp.ticket.domain.model.LifecycleTicket;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketAppService ticketAppService;

    public TicketController(TicketAppService ticketAppService) {
        this.ticketAppService = ticketAppService;
    }

    @PostMapping
    public LifecycleTicket apply(@RequestBody Map<String, String> body) {
        return ticketAppService.apply(body.get("applicant"), body.get("resourceId"));
    }

    @PostMapping("/{id}/approve")
    public LifecycleTicket approve(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ticketAppService.approve(id, body.get("operator"), body.get("comment"));
    }
}
