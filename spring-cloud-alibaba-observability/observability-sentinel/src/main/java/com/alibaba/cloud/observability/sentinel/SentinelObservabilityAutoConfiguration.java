package com.alibaba.cloud.observability.sentinel;

import com.alibaba.cloud.observability.service.TrafficMetricsService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Sentinel可观测性自动配置类
 *
 * @author Observability Team
 * @since 2023.0.0.0
 */
@Configuration
@ConditionalOnClass(name = {"com.alibaba.csp.sentinel.SphU", "com.alibaba.csp.sentinel.node.ClusterNode"})
public class SentinelObservabilityAutoConfiguration {
    
    @Bean
    @ConditionalOnMissingBean(TrafficMetricsService.class)
    public TrafficMetricsService sentinelTrafficMetricsService() {
        return new SentinelTrafficMetricsServiceImpl();
    }
}