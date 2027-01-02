package com.camp.bootstrap.schedule;

import com.camp.notification.application.service.NotifyTemplateAppService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 启动时补齐 notify_template 默认模板（已存在的编码不覆盖，支持热改）。 */
@Component
public class TemplateSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TemplateSeedRunner.class);

    private final NotifyTemplateAppService templateAppService;

    public TemplateSeedRunner(NotifyTemplateAppService templateAppService) {
        this.templateAppService = templateAppService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int added = templateAppService.seedMissingDefaults();
            log.debug("[启动] 通知模板种子检查完成 added={}", added);
        } catch (Exception e) {
            log.warn("[启动] 通知模板种子写入失败: {}", e.getMessage());
        }
    }
}
