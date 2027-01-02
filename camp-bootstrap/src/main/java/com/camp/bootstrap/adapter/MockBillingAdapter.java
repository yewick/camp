package com.camp.bootstrap.adapter;

import com.camp.resource.domain.model.CloudResource;
import com.camp.resource.domain.model.ResourceStatus;
import com.camp.resource.domain.repository.CloudResourceRepository;
import com.camp.shared.model.Money;
import com.camp.shared.port.BillingPort;
import com.camp.shared.port.ResourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 账单 Mock 适配器：按台账中各资源（不含已释放）的月费生成账单，按 项目 × 资源类型 聚合。
 * 未归属项目的资源归入 “未分配”。无随机性，同一账期重复拉取结果一致。
 */
@Component
public class MockBillingAdapter implements BillingPort {

    private static final Logger log = LoggerFactory.getLogger(MockBillingAdapter.class);
    public static final String UNASSIGNED_PROJECT = "未分配";

    private final CloudResourceRepository resourceRepository;

    public MockBillingAdapter(CloudResourceRepository resourceRepository) {
        this.resourceRepository = resourceRepository;
    }

    @Override
    public List<BillLine> fetchMonthlyBills(String billingMonth) {
        Map<String, Acc> grouped = new LinkedHashMap<>();
        for (CloudResource resource : resourceRepository.findAll()) {
            if (resource.getStatus() == ResourceStatus.RELEASED) {
                continue;
            }
            if (resource.getMonthlyCost() == null) {
                continue;
            }
            String project = resource.getProject() == null || resource.getProject().isBlank()
                    ? UNASSIGNED_PROJECT
                    : resource.getProject();
            String key = project + "\u0000" + resource.getResourceType();
            grouped.computeIfAbsent(key, k -> new Acc(project, resource.getResourceType()))
                    .add(resource.getMonthlyCost(), resource.getOwner());
        }
        List<BillLine> lines = grouped.values().stream()
                .map(acc -> new BillLine(acc.project, null, ResourceType.valueOf(acc.resourceType), acc.total))
                .toList();
        log.debug("[Mock账单] 生成账单 billingMonth={} lines={}", billingMonth, lines.size());
        return lines;
    }

    private static final class Acc {
        private final String project;
        private final String resourceType;
        private Money total = Money.ZERO;

        private Acc(String project, String resourceType) {
            this.project = project;
            this.resourceType = resourceType;
        }

        private void add(Money cost, String owner) {
            this.total = this.total.add(cost);
        }
    }
}
