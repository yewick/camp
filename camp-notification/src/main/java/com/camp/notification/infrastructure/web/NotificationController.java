package com.camp.notification.infrastructure.web;

import com.camp.notification.application.service.NotifyMessageAppService;
import com.camp.notification.application.service.NotifyTemplateAppService;
import com.camp.notification.domain.model.NotifyMessage;
import com.camp.notification.domain.model.NotifyTemplate;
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

/** 通知接口：消息列表、模板管理。 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotifyMessageAppService messageAppService;
    private final NotifyTemplateAppService templateAppService;

    public NotificationController(NotifyMessageAppService messageAppService,
                                  NotifyTemplateAppService templateAppService) {
        this.messageAppService = messageAppService;
        this.templateAppService = templateAppService;
    }

    /** 通知列表：/api/notifications?receiver=chenyu */
    @GetMapping
    public List<NotifyMessage> list(@RequestParam(required = false) String receiver) {
        return messageAppService.list(receiver);
    }

    @GetMapping("/templates")
    public List<NotifyTemplate> templates() {
        return templateAppService.list();
    }

    @PutMapping("/templates/{code}")
    public NotifyTemplate saveTemplate(@PathVariable String code, @RequestBody Map<String, String> body) {
        return templateAppService.save(code, body.get("title"), body.get("body"));
    }

    @DeleteMapping("/templates/{code}")
    public Map<String, Object> deleteTemplate(@PathVariable String code) {
        templateAppService.delete(code);
        return Map.of("deleted", code);
    }
}
