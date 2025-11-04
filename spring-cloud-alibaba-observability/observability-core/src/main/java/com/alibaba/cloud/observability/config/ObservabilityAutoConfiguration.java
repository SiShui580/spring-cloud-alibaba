package com.alibaba.cloud.observability.config;

import com.alibaba.cloud.observability.service.DataCollectionService;
import com.alibaba.cloud.observability.service.FaultDetectionService;
import com.alibaba.cloud.observability.service.ReinforcementLearningService;
import com.alibaba.cloud.observability.service.ActionExecutionService;
import com.alibaba.cloud.observability.service.SystemOptimizationService;
import com.alibaba.cloud.observability.service.impl.DataCollectionServiceImpl;
import com.alibaba.cloud.observability.service.impl.FaultDetectionServiceImpl;
import com.alibaba.cloud.observability.service.impl.ReinforcementLearningServiceImpl;
import com.alibaba.cloud.observability.service.impl.ActionExecutionServiceImpl;
import com.alibaba.cloud.observability.service.impl.SystemOptimizationServiceImpl;
import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.csp.sentinel.datasource.ReadableDataSource;
import com.alibaba.csp.sentinel.datasource.nacos.NacosDataSource;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.List;
import java.util.Properties;

/**
 * 可观测性模块自动配置类
 * 配置所有服务Bean和相关组件
 */
@Configuration
public class ObservabilityAutoConfiguration {

    @Value("${nacos.discovery.server-addr:localhost:8848}")
    private String nacosServerAddr;

    @Value("${nacos.discovery.namespace:}")
    private String nacosNamespace;

    @Value("${sentinel.datasource.nacos.server-addr:localhost:8848}")
    private String sentinelNacosServerAddr;

    @Value("${sentinel.datasource.nacos.group-id:SENTINEL_GROUP}")
    private String sentinelNacosGroupId;

    @Value("${sentinel.datasource.nacos.data-id:${spring.application.name}-degrade-rules}")
    private String sentinelNacosDataId;

    /**
     * 配置Nacos命名服务
     */
    @Bean
    @ConditionalOnMissingBean(NamingService.class)
    public NamingService namingService() throws Exception {
        Properties properties = new Properties();
        properties.setProperty("serverAddr", nacosServerAddr);
        if (nacosNamespace != null && !nacosNamespace.isEmpty()) {
            properties.setProperty("namespace", nacosNamespace);
        }
        return NamingFactory.createNamingService(properties);
    }

    /**
     * 配置Sentinel熔断规则数据源
     */
    @Bean
    @ConditionalOnMissingBean(name = "degradeRuleDataSource")
    public ReadableDataSource<String, List<DegradeRule>> degradeRuleDataSource() {
        return new NacosDataSource<>(
                sentinelNacosServerAddr,
                sentinelNacosGroupId,
                sentinelNacosDataId,
                source -> JSON.parseObject(source, new TypeReference<List<DegradeRule>>() {})
        );
    }

    /**
     * 配置任务调度器
     */
    @Bean
    @ConditionalOnMissingBean(TaskScheduler.class)
    public TaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(5);
        scheduler.setThreadNamePrefix("observability-scheduler-");
        return scheduler;
    }

    /**
     * 配置数据收集服务
     */
    @Bean
    @ConditionalOnMissingBean(DataCollectionService.class)
    public DataCollectionService dataCollectionService(NamingService namingService) {
        return new DataCollectionServiceImpl(namingService);
    }

    /**
     * 配置故障检测服务
     */
    @Bean
    @ConditionalOnMissingBean(FaultDetectionService.class)
    public FaultDetectionService faultDetectionService(DataCollectionService dataCollectionService) {
        return new FaultDetectionServiceImpl(dataCollectionService);
    }

    /**
     * 配置强化学习服务
     */
    @Bean
    @ConditionalOnMissingBean(ReinforcementLearningService.class)
    public ReinforcementLearningService reinforcementLearningService() {
        return new ReinforcementLearningServiceImpl();
    }

    /**
     * 配置动作执行服务
     */
    @Bean
    @ConditionalOnMissingBean(ActionExecutionService.class)
    public ActionExecutionService actionExecutionService(DataCollectionService dataCollectionService, NamingService namingService, NacosDataSourceProperties nacosDataSourceProperties) {
        return new ActionExecutionServiceImpl(dataCollectionService, namingService, nacosDataSourceProperties);
    }

    /**
     * 配置系统优化服务
     */
    @Bean
    @ConditionalOnMissingBean(SystemOptimizationService.class)
    public SystemOptimizationService systemOptimizationService(
            DataCollectionService dataCollectionService,
            FaultDetectionService faultDetectionService,
            ReinforcementLearningService reinforcementLearningService,
            ActionExecutionService actionExecutionService,
            TaskScheduler taskScheduler) {
        return new SystemOptimizationServiceImpl(
                dataCollectionService,
                faultDetectionService,
                reinforcementLearningService,
                actionExecutionService,
                taskScheduler);
    }
}