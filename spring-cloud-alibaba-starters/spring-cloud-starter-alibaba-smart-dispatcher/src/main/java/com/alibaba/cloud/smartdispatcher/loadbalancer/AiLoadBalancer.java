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

package com.alibaba.cloud.smartdispatcher.loadbalancer;

import com.alibaba.cloud.smartdispatcher.metrics.MetricsCollector;
import com.alibaba.cloud.smartdispatcher.metrics.ServiceMetrics;
import com.alibaba.cloud.smartdispatcher.model.ServiceInstance;
import com.alibaba.cloud.smartdispatcher.model.ServiceTopology;
import com.alibaba.cloud.smartdispatcher.topology.ServiceTopologyService;
import org.springframework.ai.chat.ChatClient;
import org.springframework.ai.chat.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.ServiceInstanceChooser;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.EmptyResponse;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.RequestDataContext;
import org.springframework.cloud.loadbalancer.core.ReactorLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * AI-based load balancer that uses machine learning model to predict optimal service instance.
 *
 * @author yourname
 */
@Component
public class AiLoadBalancer implements ReactorLoadBalancer<ServiceInstance> {

    private final ServiceInstanceListSupplier serviceInstanceListSupplier;
    private final ServiceTopologyService serviceTopologyService;
    private final MetricsCollector metricsCollector;
    private final ChatClient chatClient;

    @Autowired
    public AiLoadBalancer(ServiceInstanceListSupplier serviceInstanceListSupplier,
                         ServiceTopologyService serviceTopologyService,
                         MetricsCollector metricsCollector,
                         ChatClient chatClient) {
        this.serviceInstanceListSupplier = serviceInstanceListSupplier;
        this.serviceTopologyService = serviceTopologyService;
        this.metricsCollector = metricsCollector;
        this.chatClient = chatClient;
    }

    @Override
    public reactor.core.publisher.Mono<org.springframework.cloud.loadbalancer.core.Response<ServiceInstance>> choose(Request request) {
        return serviceInstanceListSupplier.get().next()
                .map(instances -> processInstanceList(instances, request))
                .map(response -> new org.springframework.cloud.loadbalancer.core.Response<>(response));
    }

    private ServiceInstance processInstanceList(List<ServiceInstance> instances, Request request) {
        if (instances.isEmpty()) {
            return null;
        }

        // Filter out unhealthy instances
        List<ServiceInstance> healthyInstances = instances.stream()
                .filter(ServiceInstance::isHealthy)
                .collect(Collectors.toList());

        if (healthyInstances.isEmpty()) {
            return null;
        }

        // Get service name from request
        String serviceName = getServiceNameFromRequest(request);

        // Get service topology and metrics
        ServiceTopology topology = serviceTopologyService.getFullServiceTopology();
        ServiceMetrics serviceMetrics = metricsCollector.getServiceMetrics(serviceName);

        // If we have enough data, use AI to predict the best instance
        if (serviceMetrics != null && serviceMetrics.getTotalRequests() > 100) {
            return predictBestInstanceWithAi(healthyInstances, serviceName, topology, request);
        }

        // Fallback to weighted random selection if not enough data for AI
        return selectWeightedRandomInstance(healthyInstances);
    }

    /**
     * Predict the best instance using AI model.
     *
     * @param instances list of healthy service instances
     * @param serviceName service name
     * @param topology service topology
     * @param request load balancer request
     * @return best service instance predicted by AI
     */
    private ServiceInstance predictBestInstanceWithAi(List<ServiceInstance> instances,
                                                     String serviceName,
                                                     ServiceTopology topology,
                                                     Request request) {
        // Prepare input data for AI model
        String input = prepareAiInput(instances, serviceName, topology, request);

        // Create prompt template
        String promptTemplate = """
            You are an AI load balancer expert. Given the following service topology, instance metrics, and request information,
            predict which service instance would be the best to handle the current request.

            Service Name: {serviceName}
            Service Topology: {topology}
            Instance Metrics: {instanceMetrics}
            Request Information: {requestInfo}

            Please return only the instance ID (ip:port) of the best instance. Do not include any other text in your response.
        """;

        // Create prompt
        Prompt prompt = new PromptTemplate(promptTemplate)
                .create(Map.of(
                        "serviceName", serviceName,
                        "topology", topology.toString(),
                        "instanceMetrics", getInstanceMetricsString(instances),
                        "requestInfo", getRequestInfoString(request)
                ));

        // Get response from AI model
        ChatResponse response = chatClient.call(prompt);
        String instanceId = response.getResult().getOutput().getContent().trim();

        // Find the instance with the predicted ID
        Optional<ServiceInstance> predictedInstance = instances.stream()
                .filter(instance -> (instance.getIp() + ":" + instance.getPort()).equals(instanceId))
                .findFirst();

        // Fallback to weighted random if AI prediction fails
        return predictedInstance.orElseGet(() -> selectWeightedRandomInstance(instances));
    }

    /**
     * Select an instance using weighted random algorithm.
     *
     * @param instances list of service instances
     * @return selected instance
     */
    private ServiceInstance selectWeightedRandomInstance(List<ServiceInstance> instances) {
        int totalWeight = instances.stream().mapToInt(ServiceInstance::getWeight).sum();
        int randomWeight = (int) (Math.random() * totalWeight) + 1;

        int currentWeight = 0;
        for (ServiceInstance instance : instances) {
            currentWeight += instance.getWeight();
            if (currentWeight >= randomWeight) {
                return instance;
            }
        }

        return instances.get(0);
    }

    /**
     * Prepare input data for AI model.
     *
     * @param instances list of service instances
     * @param serviceName service name
     * @param topology service topology
     * @param request load balancer request
     * @return prepared input string
     */
    private String prepareAiInput(List<ServiceInstance> instances,
                                 String serviceName,
                                 ServiceTopology topology,
                                 Request request) {
        StringBuilder inputBuilder = new StringBuilder();

        inputBuilder.append("Service Name: ").append(serviceName).append("\n");
        inputBuilder.append("Service Topology: ").append(topology.toString()).append("\n");
        inputBuilder.append("Instance Metrics: ").append(getInstanceMetricsString(instances)).append("\n");
        inputBuilder.append("Request Information: ").append(getRequestInfoString(request)).append("\n");

        return inputBuilder.toString();
    }

    /**
     * Get instance metrics as a string.
     *
     * @param instances list of service instances
     * @return instance metrics string
     */
    private String getInstanceMetricsString(List<ServiceInstance> instances) {
        StringBuilder metricsBuilder = new StringBuilder();

        for (ServiceInstance instance : instances) {
            var instanceMetrics = metricsCollector.getInstanceMetrics(instance);
            if (instanceMetrics != null) {
                metricsBuilder.append(instance.getIp()).append(":").append(instance.getPort())
                        .append(" - QPS: ").append(instanceMetrics.getQps())
                        .append(", Avg RT: ").append(instanceMetrics.getAverageResponseTime())
                        .append(", Connections: ").append(instanceMetrics.getCurrentConnections())
                        .append(", Weight: ").append(instance.getWeight())
                        .append("\n");
            }
        }

        return metricsBuilder.toString();
    }

    /**
     * Get request information as a string.
     *
     * @param request load balancer request
     * @return request information string
     */
    private String getRequestInfoString(Request request) {
        StringBuilder requestBuilder = new StringBuilder();

        if (request instanceof RequestDataContext) {
            RequestDataContext requestDataContext = (RequestDataContext) request;
            requestBuilder.append("Request URI: ").append(requestDataContext.getClientRequest().getURI())
                    .append(", HTTP Method: ").append(requestDataContext.getClientRequest().getMethod());
        } else {
            requestBuilder.append("Request Type: ").append(request.getClass().getSimpleName());
        }

        return requestBuilder.toString();
    }

    /**
     * Get service name from request.
     *
     * @param request load balancer request
     * @return service name
     */
    private String getServiceNameFromRequest(Request request) {
        if (request instanceof RequestDataContext) {
            RequestDataContext requestDataContext = (RequestDataContext) request;
            return requestDataContext.getClientRequest().getURI().getHost();
        }
        return "unknown-service";
    }
}