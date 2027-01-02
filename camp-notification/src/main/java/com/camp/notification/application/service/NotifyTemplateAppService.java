package com.camp.notification.application.service;

import com.camp.notification.domain.model.NotifyTemplate;
import com.camp.notification.domain.repository.NotifyTemplateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 消息模板管理与默认模板种子（幂等 upsert，不覆盖已热改的模板）。 */
@Service
public class NotifyTemplateAppService {

    private static final Logger log = LoggerFactory.getLogger(NotifyTemplateAppService.class);

    /** 内置默认模板。 */
    public static final List<NotifyTemplate> DEFAULTS = List.of(
            new NotifyTemplate("IDLE_WARNING", "疑似闲置资源预警",
                    "资源 {resourceName}（{accountId}）连续 {days} 天 CPU/连接数低于阈值，请确认是否仍在使用。"),
            new NotifyTemplate("BUDGET_EXCEEDED", "预算超支预警",
                    "项目 {project} 在 {month} 的费用 {actual} 已超过预算 {budget}。"),
            new NotifyTemplate("RESOURCE_EXPIRING", "云资源即将到期",
                    "资源 {resourceName}（{accountId}）将于 {expireDate} 到期，请及时续费或释放。"),
            new NotifyTemplate("TICKET_APPROVED", "工单审批通过",
                    "您提交的工单 #{ticketId}（{type}，资源 {resourceId}）已由 {operator} 审批通过。{comment}"),
            new NotifyTemplate("TICKET_REJECTED", "工单被驳回",
                    "您提交的工单 #{ticketId}（{type}，资源 {resourceId}）被 {operator} 驳回。原因：{comment}"),
            new NotifyTemplate("TICKET_EXECUTED", "工单已执行",
                    "您的工单 #{ticketId}（{type}，资源 {resourceId}）已执行完成：{result}。"));

    private final NotifyTemplateRepository repository;

    public NotifyTemplateAppService(NotifyTemplateRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<NotifyTemplate> list() {
        List<NotifyTemplate> templates = repository.findAll();
        log.debug("[查询] 消息模板列表 count={}", templates.size());
        return templates;
    }

    @Transactional
    public NotifyTemplate save(String code, String title, String body) {
        NotifyTemplate template = new NotifyTemplate(code, title, body);
        repository.save(template);
        log.info("[修改] 消息模板保存 code={} title={}", code, title);
        return template;
    }

    @Transactional
    public void delete(String code) {
        repository.deleteByCode(code);
        log.info("[删除] 消息模板 code={}", code);
    }

    /** 启动时补齐缺失的默认模板：已有（可能已热改）的编码不覆盖。 */
    @Transactional
    public int seedMissingDefaults() {
        int added = 0;
        for (NotifyTemplate template : DEFAULTS) {
            if (repository.findByCode(template.code()).isEmpty()) {
                repository.save(template);
                added++;
            }
        }
        if (added > 0) {
            log.info("[通知] 默认模板种子写入 added={}", added);
        }
        return added;
    }
}
