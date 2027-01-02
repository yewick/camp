package com.camp.shared.port;

import java.util.List;

/**
 * 云厂商出站端口。真实实现走各云 SDK（代理/NAT 网关/负载均衡……），
 * 本期由 camp-bootstrap 中的 Mock 适配器提供数据。
 */
public interface CloudProviderPort {

    /** 拉取某个云账号下的全部资源。 */
    List<CloudResourceSnapshot> listResources(String accountId);

    /** 资源生命周期动作：开通、续费、释放。 */
    void executeLifecycleAction(LifecycleAction action);

    /**
     * 按资源自身唯一标识执行生命周期动作（释放/续费无需提前知道账号），
     * 返回云侧执行结果，供工单流水记录回执；未知资源抛 {@link IllegalStateException}。
     */
    CloudActionReceipt executeResourceLifecycle(String resourceRef, ActionType type);

    record LifecycleAction(String accountId, String providerResourceId, ActionType type) {
    }

    /** 云侧执行回执：externalRef 为云侧动作单号，summary 为结果摘要。 */
    record CloudActionReceipt(String externalRef, String summary) {
    }

    enum ActionType {
        PROVISION, RENEW, RELEASE
    }
}
