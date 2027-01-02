package com.camp.bootstrap.schedule;

import com.camp.idle.application.service.IdleDetectionAppService;
import com.camp.idle.application.service.IdleDetectionAppService.DetectionSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 闲置判定定时任务：每日 02:30（资源同步任务之后）执行一轮。 */
@Component
public class IdleDetectionJob {

    private static final Logger log = LoggerFactory.getLogger(IdleDetectionJob.class);

    private final IdleDetectionAppService detectionAppService;

    public IdleDetectionJob(IdleDetectionAppService detectionAppService) {
        this.detectionAppService = detectionAppService;
    }

    @Scheduled(cron = "0 30 2 * * *")
    public void detectIdle() {
        log.info("[定时任务] 闲置判定开始");
        try {
            DetectionSummary summary = detectionAppService.detectAll();
            log.info("[定时任务] 闲置判定结束 scanned={} idle={} skipped={}",
                    summary.scanned(), summary.idle(), summary.skipped());
        } catch (Exception e) {
            log.error("[定时任务] 闲置判定失败", e);
        }
    }
}
