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

package com.alibaba.cloud.smartdispatcher.seata;

import com.alibaba.cloud.smartdispatcher.metrics.MetricsCollector;
import com.alibaba.cloud.smartdispatcher.metrics.ServiceMetrics;
import com.alibaba.cloud.smartdispatcher.model.ServiceInstance;
import com.alibaba.cloud.smartdispatcher.model.ServiceTopology;
import com.alibaba.cloud.smartdispatcher.topology.ServiceTopologyService;
import io.seata.core.context.RootContext;
import io.seata.tm.api.GlobalTransactionContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Optimizer for Seata distributed transactions.
 *
 * @author yourname
 */
@Component
public class SeataTransactionOptimizer {

    private final ServiceTopologyService serviceTopologyService;
    private final MetricsCollector metricsCollector;

    @Autowired
    public SeataTransactionOptimizer(ServiceTopologyService serviceTopologyService,
                                     MetricsCollector metricsCollector) {
        this.serviceTopologyService = serviceTopologyService;
        this.metricsCollector = metricsCollector;
    }

    /**
     * Optimize transaction routing based on service topology and metrics.
     *
     * @param serviceName service name
     * @return optimal service instance for transaction
     */
    public Optional<ServiceInstance> optimizeTransactionRouting(String serviceName) {
        ServiceTopology topology = serviceTopologyService.getFullServiceTopology();
        List<ServiceInstance> instances = topology.getServiceInstances(serviceName);

        if (instances.isEmpty()) {
            return Optional.empty();
        }

        // Filter out unhealthy instances
        List<ServiceInstance> healthyInstances = instances.stream()
                .filter(ServiceInstance::isHealthy)
                .collect(Collectors.toList());

        if (healthyInstances.isEmpty()) {
            return Optional.empty();
        }

        // Get service metrics
        ServiceMetrics serviceMetrics = metricsCollector.getServiceMetrics(serviceName);

        // If we have metrics, use them to select the best instance
        if (serviceMetrics != null) {
            return healthyInstances.stream()
                    .min((a, b) -> {
                        // Calculate a composite score based on multiple metrics
                        double scoreA = calculateInstanceScore(a);
                        double scoreB = calculateInstanceScore(b);
                        return Double.compare(scoreA, scoreB);
                    });
        }

        // Fallback to random selection if no metrics are available
        int randomIndex = (int) (Math.random() * healthyInstances.size());
        return Optional.of(healthyInstances.get(randomIndex));
    }

    /**
     * Predict transaction timeout based on service metrics and topology.
     *
     * @param serviceName service name
     * @param operation operation name
     * @return predicted timeout in milliseconds
     */
    public long predictTransactionTimeout(String serviceName, String operation) {
        ServiceMetrics serviceMetrics = metricsCollector.getServiceMetrics(serviceName);

        if (serviceMetrics != null) {
            // Use average response time as base and add some buffer
            long baseTimeout = serviceMetrics.getAverageResponseTime();
            // Add buffer based on service load (QPS)
            double loadFactor = Math.min(5.0, 1.0 + (serviceMetrics.getQps() / 1000.0));
            return (long) (baseTimeout * loadFactor * 2);
        }

        // Fallback to default timeout if no metrics are available
        return 30000; // 30 seconds
    }

    /**
     * Optimize transaction retry policy based on service metrics.
     *
     * @param serviceName service name
     * @return optimized retry policy
     */
    public RetryPolicy optimizeTransactionRetryPolicy(String serviceName) {
        ServiceMetrics serviceMetrics = metricsCollector.getServiceMetrics(serviceName);

        if (serviceMetrics != null) {
            double failureRate = (double) serviceMetrics.getFailedRequests() / 
                    Math.max(1, serviceMetrics.getTotalRequests());

            // Adjust retry policy based on failure rate
            if (failureRate < 0.01) {
                return new RetryPolicy(0, 0); // No retry
            } else if (failureRate < 0.05) {
                return new RetryPolicy(1, 1000); // 1 retry with 1s delay
            } else if (failureRate < 0.1) {
                return new RetryPolicy(2, 2000); // 2 retries with 2s delay
            } else {
                return new RetryPolicy(3, 3000); // 3 retries with 3s delay
            }
        }

        // Fallback to default retry policy
        return new RetryPolicy(1, 1000);
    }

    /**
     * Check if transaction should be split based on service topology and metrics.
     *
     * @param transactionName transaction name
     * @param participantServices list of participant services
     * @return true if transaction should be split, false otherwise
     */
    public boolean shouldSplitTransaction(String transactionName, List<String> participantServices) {
        ServiceTopology topology = serviceTopologyService.getFullServiceTopology();

        // Check if services are in different clusters or regions
        Map<String, List<String>> clusters = participantServices.stream()
                .flatMap(service -> topology.getServiceInstances(service).stream())
                .collect(Collectors.groupingBy(ServiceInstance::getClusterName,
                        Collectors.mapping(ServiceInstance::getServiceName, Collectors.toList())));

        // If services are in multiple clusters, split the transaction
        if (clusters.size() > 1) {
            return true;
        }

        // Check if transaction involves high-latency services
        boolean hasHighLatencyService = participantServices.stream()
                .map(metricsCollector::getServiceMetrics)
                .anyMatch(metrics -> metrics != null && metrics.getAverageResponseTime() > 500);

        // If transaction involves high-latency services, consider splitting
        return hasHighLatencyService;
    }

    /**
     * Calculate composite score for an instance based on metrics.
     *
     * @param instance service instance
     * @return composite score (lower is better)
     */
    private double calculateInstanceScore(ServiceInstance instance) {
        // Get instance metrics
        var instanceMetrics = metricsCollector.getInstanceMetrics(instance);

        if (instanceMetrics == null) {
            // If no metrics, use weight as base
            return 1.0 / instance.getWeight();
        }

        // Calculate score based on multiple metrics
        double qpsScore = instanceMetrics.getQps() / 1000.0; // Normalize QPS
        double responseTimeScore = instanceMetrics.getAverageResponseTime() / 100.0; // Normalize response time
        double connectionScore = instanceMetrics.getCurrentConnections() / 100.0; // Normalize connections
        double weightScore = 1.0 / instance.getWeight(); // Higher weight = lower score

        // Combine scores with weights
        return (qpsScore * 0.3) + (responseTimeScore * 0.4) + (connectionScore * 0.2) + (weightScore * 0.1);
    }

    /**
     * Class representing retry policy.
     */
    public static class RetryPolicy {
        private final int maxRetries;
        private final long delayMs;

        public RetryPolicy(int maxRetries, long delayMs) {
            this.maxRetries = maxRetries;
            this.delayMs = delayMs;
        }

        public int getMaxRetries() {
            return maxRetries;
        }

        public long getDelayMs() {
            return delayMs;
        }
    }
}