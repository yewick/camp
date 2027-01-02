package com.camp.idle.infrastructure.web;

import com.camp.idle.application.service.IdleDetectionAppService;
import com.camp.idle.application.service.IdleDetectionAppService.DetectionSummary;
import com.camp.idle.application.service.IdleRecordAppService;
import com.camp.idle.domain.model.IdleRecord;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** 闲置记录查询 + 手动触发判定（定时任务同入口）。 */
@RestController
@RequestMapping("/api/idle")
public class IdleRecordController {

    private final IdleRecordAppService recordAppService;
    private final IdleDetectionAppService detectionAppService;

    public IdleRecordController(IdleRecordAppService recordAppService, IdleDetectionAppService detectionAppService) {
        this.recordAppService = recordAppService;
        this.detectionAppService = detectionAppService;
    }

    /** /api/idle/records?accountId=acc-prod-01&providerResourceId=i-0a1b2c3d&detectedOn=2027-01-02 */
    @GetMapping("/records")
    public List<IdleRecord> records(@RequestParam(required = false) String accountId,
                                    @RequestParam(required = false) String providerResourceId,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate detectedOn) {
        return recordAppService.search(accountId, providerResourceId, detectedOn);
    }

    @GetMapping("/records/{id}")
    public IdleRecord recordDetail(@PathVariable Long id) {
        return recordAppService.getById(id);
    }

    /** 手动触发一轮闲置判定。 */
    @PostMapping("/run")
    public DetectionSummary run() {
        return detectionAppService.detectAll();
    }
}
