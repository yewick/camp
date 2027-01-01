package com.camp.bootstrap.schedule;

import com.camp.resource.application.port.ExpiryReminderPort;
import com.camp.resource.application.service.ResourceSyncAppService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/** 多账号资源同步定时任务（幂等锁在 ResourceSyncAppService 内通过 Redis 端口保证）+ 到期提醒。 */
@Component
public class ResourceSyncJob {

    private final ResourceSyncAppService syncAppService;
    private final ExpiryReminderPort expiryReminderPort;

    public ResourceSyncJob(ResourceSyncAppService syncAppService, ExpiryReminderPort expiryReminderPort) {
        this.syncAppService = syncAppService;
        this.expiryReminderPort = expiryReminderPort;
    }

    @Scheduled(cron = "0 0 2 * * *")
    public void syncAllAccounts() {
        for (String accountId : List.of("acc-prod-01", "acc-finance-02")) {
            syncAppService.syncAccount(accountId);
        }
    }

    @Scheduled(cron = "0 0 9 * * *")
    public void remindExpiring() {
        expiryReminderPort.remindExpiring();
    }
}
