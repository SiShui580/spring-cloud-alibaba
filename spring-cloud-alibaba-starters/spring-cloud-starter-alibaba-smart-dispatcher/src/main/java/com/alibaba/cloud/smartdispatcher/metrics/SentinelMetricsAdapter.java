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
import com.alibaba.csp.sentinel.metric.extension.MetricExtension;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Adapter for collecting metrics from Sentinel.
 *
 * @author yourname
 */
@Component
public class SentinelMetricsAdapter implements MetricExtension {

    private final MetricsCollector metricsCollector;
    private final Map<String, ServiceInstance> instanceMap = new ConcurrentHashMap<>();

    @Autowired
    public SentinelMetricsAdapter(MetricsCollector metricsCollector) {
        this.metricsCollector = metricsCollector;
    }

    @Override
    public void addPass(String resource, int count, Object... args) {
        if (isServiceResource(resource)) {
            String serviceName = extractServiceName(resource);
            updateServiceMetrics(serviceName, count, 0, 0, 0);
            updateInstanceMetrics(resource, count, 0, 0, 0);
        }
    }

    @Override
    public void addBlock(String resource, int count, BlockException e, Object... args) {
        if (isServiceResource(resource)) {
            String serviceName = extractServiceName(resource);
            updateServiceMetrics(serviceName, 0, count, 0, 0);
            updateInstanceMetrics(resource, 0, count, 0, 0);
        }
    }

    @Override
    public void addSuccess(String resource, int count, Object... args) {
        if (isServiceResource(resource)) {
            String serviceName = extractServiceName(resource);
            updateServiceMetrics(serviceName, 0, 0, count, 0);
            updateInstanceMetrics(resource, 0, 0, count, 0);
        }
    }

    @Override
    public void addException(String resource, int count, Throwable throwable, Object... args) {
        if (isServiceResource(resource)) {
            String serviceName = extractServiceName(resource);
            updateServiceMetrics(serviceName, 0, 0, 0, count);
            updateInstanceMetrics(resource, 0, 0, 0, count);
        }
    }

    @Override
    public void addRt(String resource, long rt, Object... args) {
        if (isServiceResource(resource)) {
            String serviceName = extractServiceName(resource);
            ServiceMetrics serviceMetrics = metricsCollector.getServiceMetrics(serviceName);
            if (serviceMetrics != null) {
                serviceMetrics.updateAverageResponseTime(rt);
                serviceMetrics.updateMaxResponseTime(rt);
            }

            InstanceMetrics instanceMetrics = getInstanceMetrics(resource);
            if (instanceMetrics != null) {
                instanceMetrics.updateAverageResponseTime(rt);
                instanceMetrics.updateMaxResponseTime(rt);
            }
        }
    }

    @Override
    public void increaseThreadNum(String resource, int count, Object... args) {
        if (isServiceResource(resource)) {
            InstanceMetrics instanceMetrics = getInstanceMetrics(resource);
            if (instanceMetrics != null) {
                for (int i = 0; i < count; i++) {
                    instanceMetrics.incrementCurrentConnections();
                }
            }
        }
    }

    @Override
    public void decreaseThreadNum(String resource, int count, Object... args) {
        if (isServiceResource(resource)) {
            InstanceMetrics instanceMetrics = getInstanceMetrics(resource);
            if (instanceMetrics != null) {
                for (int i = 0; i < count; i++) {
                    instanceMetrics.decrementCurrentConnections();
                }
            }
        }
    }

    /**
     * Register a service instance with its resource name.
     *
     * @param resource Sentinel resource name
     * @param instance service instance
     */
    public void registerInstance(String resource, ServiceInstance instance) {
        instanceMap.put(resource, instance);
    }

    /**
     * Unregister a service instance.
     *
     * @param resource Sentinel resource name
     */
    public void unregisterInstance(String resource) {
        instanceMap.remove(resource);
    }

    private boolean isServiceResource(String resource) {
        // 假设服务资源名称格式为：serviceName:methodName
        return resource != null && resource.contains("_");
    }

    private String extractServiceName(String resource) {
        if (resource != null && resource.contains("_")) {
            return resource.split("_")[0];
        }
        return resource;
    }

    private void updateServiceMetrics(String serviceName, long pass, long block, long success, long exception) {
        ServiceMetrics metrics = metricsCollector.getServiceMetrics(serviceName);
        if (metrics == null) {
            metrics = new ServiceMetrics(serviceName);
            metricsCollector.updateServiceMetrics(serviceName, metrics);
        }

        for (long i = 0; i < pass; i++) {
            metrics.incrementTotalRequests();
        }
        for (long i = 0; i < block; i++) {
            metrics.incrementBlockedRequests();
        }
        for (long i = 0; i < success; i++) {
            metrics.incrementSuccessfulRequests();
        }
        for (long i = 0; i < exception; i++) {
            metrics.incrementFailedRequests();
        }
    }

    private void updateInstanceMetrics(String resource, long pass, long block, long success, long exception) {
        InstanceMetrics metrics = getInstanceMetrics(resource);
        if (metrics == null) {
            return;
        }

        for (long i = 0; i < pass; i++) {
            metrics.incrementTotalRequests();
        }
        for (long i = 0; i < block; i++) {
            metrics.incrementBlockedRequests();
        }
        for (long i = 0; i < success; i++) {
            metrics.incrementSuccessfulRequests();
        }
        for (long i = 0; i < exception; i++) {
            metrics.incrementFailedRequests();
        }
    }

    private InstanceMetrics getInstanceMetrics(String resource) {
        ServiceInstance instance = instanceMap.get(resource);
        if (instance == null) {
            return null;
        }

        InstanceMetrics metrics = metricsCollector.getInstanceMetrics(instance);
        if (metrics == null) {
            metrics = new InstanceMetrics(instance);
            metricsCollector.updateInstanceMetrics(instance, metrics);
        }
        return metrics;
    }
}