package com.camp.bootstrap.config;

import com.camp.idle.domain.service.IdleDetectionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 装配纯领域服务：domain 保持无框架依赖，由 bootstrap 注册为 Bean。 */
@Configuration
public class IdleDomainConfig {

    @Bean
    public IdleDetectionService idleDetectionService() {
        return new IdleDetectionService();
    }
}
