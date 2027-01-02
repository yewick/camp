package com.camp.bootstrap.adapter;

import com.camp.shared.model.Money;
import com.camp.shared.port.CloudProviderPort;
import com.camp.shared.port.CloudResourceSnapshot;
import com.camp.shared.port.ResourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 云厂商 API 的 Mock 适配器：按账号返回固定的演示数据集。 */
@Component
public class MockCloudProviderAdapter implements CloudProviderPort {

    private static final Logger log = LoggerFactory.getLogger(MockCloudProviderAdapter.class);

    private static final Map<String, List<CloudResourceSnapshot>> DATASET = Map.of(
            "acc-prod-01", List.of(
                    new CloudResourceSnapshot("acc-prod-01", "i-0a1b2c3d", "order-service-ecs",
                            ResourceType.ECS, "cn-hangzhou", "ecs.g6.large", Money.of("680.00"),
                            LocalDate.now().plusDays(12), Map.of("env", "prod", "team", "order"),
                            "order-platform", "prod", "zhangwei"),
                    new CloudResourceSnapshot("acc-prod-01", "rm-0x9y8z7", "order-mysql",
                            ResourceType.RDS, "cn-hangzhou", "rds.mysql.c1.large", Money.of("1450.00"),
                            LocalDate.now().plusDays(180), Map.of("env", "prod", "team", "order"),
                            "order-platform", "prod", "zhangwei")
            ),
            "acc-finance-02", List.of(
                    new CloudResourceSnapshot("acc-finance-02", "oss-fin-01", "settlement-reports",
                            ResourceType.OSS, "cn-shanghai", "standard", Money.of("210.00"),
                            null, Map.of("env", "prod", "team", "finance"),
                            "finance-report", "prod", "chenyu"),
                    new CloudResourceSnapshot("acc-finance-02", "lb-0k2j1h", "finance-slb",
                            ResourceType.SLB, "cn-shanghai", "slb.s2.small", Money.of("320.00"),
                            LocalDate.now().plusDays(25), Map.of("env", "staging", "team", "finance"),
                            "finance-report", "staging", "chenyu")
            )
    );

    @Override
    public List<CloudResourceSnapshot> listResources(String accountId) {
        return DATASET.getOrDefault(accountId, List.of());
    }

    @Override
    public void executeLifecycleAction(LifecycleAction action) {
        log.info("[Mock云厂商] 生命周期动作 account={} resource={} action={}",
                action.accountId(), action.providerResourceId(), action.type());
    }

    /** Mock 执行：语义校验通过即返回成功回执（不开通真实资源），单号形如 MOCK-PROVISION-xxxx。 */
    @Override
    public CloudActionReceipt executeResourceLifecycle(String resourceRef, ActionType type) {
        if (resourceRef == null || resourceRef.isBlank()) {
            throw new IllegalStateException("云侧资源标识不能为空");
        }
        String externalRef = "MOCK-" + type.name() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("[Mock云厂商] 执行生命周期动作 resource={} action={} receipt={}", resourceRef, type, externalRef);
        return new CloudActionReceipt(externalRef, "mock " + type.name().toLowerCase() + " ok");
    }
}
