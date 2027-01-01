package com.camp.shared.event;

import java.time.Instant;

/** 进程内领域事件标记接口；模块化单体阶段以 Spring 事件总线传递，后续可整体迁移至 MQ。 */
public interface DomainEvent {

    default Instant occurredOn() {
        return Instant.now();
    }
}
