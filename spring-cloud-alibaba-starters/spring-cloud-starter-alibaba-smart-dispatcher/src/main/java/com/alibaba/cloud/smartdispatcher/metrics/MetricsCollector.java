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

package com.alibaba.cloud.smartdispatcher.metrics;

import com.alibaba.cloud.smartdispatcher.model.ServiceInstance;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Metrics collector for collecting and storing service metrics.
 *
 * @author yourname
 */
@Component
public class MetricsCollector {

    private final Map<String, ServiceMetrics> serviceMetricsMap = new ConcurrentHashMap<>();
    private final Map<String, InstanceMetrics> instanceMetricsMap = new ConcurrentHashMap<>();

    /**
     * Update metrics for a service.
     *
     * @param serviceName service name
     * @param metrics service metrics
     */
    public void updateServiceMetrics(String serviceName, ServiceMetrics metrics) {
        serviceMetricsMap.put(serviceName, metrics);
    }

    /**
     * Update metrics for a service instance.
     *
     * @param instance service instance
     * @param metrics instance metrics
     */
    public void updateInstanceMetrics(ServiceInstance instance, InstanceMetrics metrics) {
        String instanceKey = getInstanceKey(instance);
        instanceMetricsMap.put(instanceKey, metrics);
    }

    /**
     * Get metrics for a service.
     *
     * @param serviceName service name
     * @return service metrics
     */
    public ServiceMetrics getServiceMetrics(String serviceName) {
        return serviceMetricsMap.get(serviceName);
    }

    /**
     * Get metrics for a service instance.
     *
     * @param instance service instance
     * @return instance metrics
     */
    public InstanceMetrics getInstanceMetrics(ServiceInstance instance) {
        String instanceKey = getInstanceKey(instance);
        return instanceMetricsMap.get(instanceKey);
    }

    /**
     * Get all service metrics.
     *
     * @return map of service names to their metrics
     */
    public Map<String, ServiceMetrics> getAllServiceMetrics() {
        return serviceMetricsMap;
    }

    /**
     * Get all instance metrics.
     *
     * @return map of instance keys to their metrics
     */
    public Map<String, InstanceMetrics> getAllInstanceMetrics() {
        return instanceMetricsMap;
    }

    /**
     * Clear all metrics.
     */
    public void clearMetrics() {
        serviceMetricsMap.clear();
        instanceMetricsMap.clear();
    }

    private String getInstanceKey(ServiceInstance instance) {
        return instance.getServiceName() + ":" + instance.getIp() + ":" + instance.getPort();
    }
}