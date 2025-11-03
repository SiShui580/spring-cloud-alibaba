/*
 * Copyright 2013-2023 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.alibaba.cloud.smartdispatcher;

import com.alibaba.cloud.smartdispatcher.autoscaler.AutoScaler;
import com.alibaba.cloud.smartdispatcher.loadbalancer.AiLoadBalancer;
import com.alibaba.cloud.smartdispatcher.metrics.MetricsCollector;
import com.alibaba.cloud.smartdispatcher.metrics.SentinelMetricsAdapter;
import com.alibaba.cloud.smartdispatcher.predictor.CongestionPredictor;
import com.alibaba.cloud.smartdispatcher.seata.SeataTransactionOptimizer;
import com.alibaba.cloud.smartdispatcher.topology.NacosServiceTopologyService;
import com.alibaba.cloud.smartdispatcher.topology.ServiceTopologyService;
import com.alibaba.nacos.api.naming.NacosNamingService;
import com.alibaba.nacos.common.utils.StringUtils;
import org.springframework.ai.chat.ChatClient;
import org.springframework.ai.openai.OpenAiChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.loadbalancer.ServiceInstanceListSupplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableMBeanExport;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Auto configuration for Smart Dispatcher module.
 *
 * @author yourname
 */
@Configuration
@EnableConfigurationProperties(SmartDispatcherProperties.class)
@EnableScheduling
@ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.enabled", havingValue = "true", matchIfMissing = true)
public class SmartDispatcherAutoConfiguration {

    @Autowired
    private SmartDispatcherProperties smartDispatcherProperties;

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.topology.enabled", havingValue = "true", matchIfMissing = true)
    public ServiceTopologyService serviceTopologyService(NacosNamingService nacosNamingService) {
        return new NacosServiceTopologyService(nacosNamingService, smartDispatcherProperties);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.metrics.enabled", havingValue = "true", matchIfMissing = true)
    public MetricsCollector metricsCollector() {
        return new MetricsCollector();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.metrics.enabled", havingValue = "true", matchIfMissing = true)
    public SentinelMetricsAdapter sentinelMetricsAdapter(MetricsCollector metricsCollector) {
        return new SentinelMetricsAdapter(metricsCollector);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.seata.enabled", havingValue = "true", matchIfMissing = true)
    public SeataTransactionOptimizer seataTransactionOptimizer(ServiceTopologyService serviceTopologyService,
                                                               MetricsCollector metricsCollector) {
        return new SeataTransactionOptimizer(serviceTopologyService, metricsCollector);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.ai.enabled", havingValue = "true", matchIfMissing = true)
    public ChatClient chatClient() {
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .withModel(smartDispatcherProperties.getAi().getModelName())
                .withTemperature(smartDispatcherProperties.getAi().getTemperature())
                .withMaxTokens(smartDispatcherProperties.getAi().getMaxTokens())
                .build();

        return new OpenAiChatClient(smartDispatcherProperties.getAi().getApiKey(), options);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.ai.enabled", havingValue = "true", matchIfMissing = true)
    public AiLoadBalancer aiLoadBalancer(ServiceInstanceListSupplier serviceInstanceListSupplier,
                                         ServiceTopologyService serviceTopologyService,
                                         MetricsCollector metricsCollector,
                                         ChatClient chatClient) {
        return new AiLoadBalancer(serviceInstanceListSupplier, serviceTopologyService, metricsCollector, chatClient);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.predictor.enabled", havingValue = "true", matchIfMissing = true)
    public CongestionPredictor congestionPredictor(ServiceTopologyService serviceTopologyService,
                                                 MetricsCollector metricsCollector,
                                                 ChatClient chatClient) {
        return new CongestionPredictor(serviceTopologyService, metricsCollector, chatClient);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(name = "spring.cloud.smart-dispatcher.autoscaler.enabled", havingValue = "true", matchIfMissing = true)
    public AutoScaler autoScaler(ServiceTopologyService serviceTopologyService,
                               CongestionPredictor congestionPredictor) {
        return new AutoScaler(serviceTopologyService, congestionPredictor);
    }
}