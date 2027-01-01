package com.camp.bootstrap.schedule;

import com.camp.resource.application.service.ResourceSyncAppService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/** 多账号资源同步定时任务。幂等键/分布式锁接入见 M2。 */
@Component
public class ResourceSyncJob {

    private final ResourceSyncAppService syncAppService;

    public ResourceSyncJob(ResourceSyncAppService syncAppService) {
        this.syncAppService = syncAppService;
    }

    @Scheduled(cron = "0 0 2 * * *")
    public void syncAllAccounts() {
        for (String accountId : List.of("acc-prod-01", "acc-finance-02")) {
            syncAppService.syncAccount(accountId);
        }
    }
}
