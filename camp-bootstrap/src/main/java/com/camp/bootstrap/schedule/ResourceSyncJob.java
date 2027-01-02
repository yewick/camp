package com.camp.bootstrap.schedule;

import com.camp.resource.application.port.ExpiryReminderPort;
import com.camp.resource.application.service.ResourceSyncAppService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/** 多账号资源同步定时任务（幂等锁在 ResourceSyncAppService 内通过 Redis 端口保证）+ 到期提醒。 */
@Component
public class ResourceSyncJob {

    private static final Logger log = LoggerFactory.getLogger(ResourceSyncJob.class);

    private final ResourceSyncAppService syncAppService;
    private final ExpiryReminderPort expiryReminderPort;

    public ResourceSyncJob(ResourceSyncAppService syncAppService, ExpiryReminderPort expiryReminderPort) {
        this.syncAppService = syncAppService;
        this.expiryReminderPort = expiryReminderPort;
    }

    @Scheduled(cron = "0 0 2 * * *")
    public void syncAllAccounts() {
        log.info("[定时任务] 多账号资源同步开始");
        for (String accountId : List.of("acc-prod-01", "acc-finance-02")) {
            try {
                int synced = syncAppService.syncAccount(accountId);
                log.info("[定时任务] 账号同步结果 account={} synced={}", accountId, synced);
            } catch (Exception e) {
                log.error("[定时任务] 账号同步失败 account={}", accountId, e);
            }
        }
        log.info("[定时任务] 多账号资源同步结束");
    }

    @Scheduled(cron = "0 0 9 * * *")
    public void remindExpiring() {
        log.info("[定时任务] 到期提醒开始");
        int count = expiryReminderPort.remindExpiring();
        log.info("[定时任务] 到期提醒结束 reminded={}", count);
    }
}
