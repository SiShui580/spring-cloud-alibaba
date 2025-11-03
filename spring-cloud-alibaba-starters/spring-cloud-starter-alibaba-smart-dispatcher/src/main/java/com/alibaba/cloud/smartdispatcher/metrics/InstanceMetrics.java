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

import java.util.concurrent.atomic.AtomicLong;

/**
 * Metrics for a service instance.
 *
 * @author yourname
 */
public class InstanceMetrics {

    private final ServiceInstance instance;
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong successfulRequests = new AtomicLong(0);
    private final AtomicLong failedRequests = new AtomicLong(0);
    private final AtomicLong blockedRequests = new AtomicLong(0);
    private final AtomicLong averageResponseTime = new AtomicLong(0);
    private final AtomicLong qps = new AtomicLong(0);
    private final AtomicLong maxResponseTime = new AtomicLong(0);
    private final AtomicLong currentConnections = new AtomicLong(0);

    public InstanceMetrics(ServiceInstance instance) {
        this.instance = instance;
    }

    // Getters

    public ServiceInstance getInstance() {
        return instance;
    }

    public long getTotalRequests() {
        return totalRequests.get();
    }

    public long getSuccessfulRequests() {
        return successfulRequests.get();
    }

    public long getFailedRequests() {
        return failedRequests.get();
    }

    public long getBlockedRequests() {
        return blockedRequests.get();
    }

    public long getAverageResponseTime() {
        return averageResponseTime.get();
    }

    public long getQps() {
        return qps.get();
    }

    public long getMaxResponseTime() {
        return maxResponseTime.get();
    }

    public long getCurrentConnections() {
        return currentConnections.get();
    }

    // Update methods

    public void incrementTotalRequests() {
        totalRequests.incrementAndGet();
    }

    public void incrementSuccessfulRequests() {
        successfulRequests.incrementAndGet();
    }

    public void incrementFailedRequests() {
        failedRequests.incrementAndGet();
    }

    public void incrementBlockedRequests() {
        blockedRequests.incrementAndGet();
    }

    public void updateAverageResponseTime(long responseTime) {
        averageResponseTime.set((averageResponseTime.get() + responseTime) / 2);
    }

    public void updateQps(long newQps) {
        qps.set(newQps);
    }

    public void updateMaxResponseTime(long responseTime) {
        if (responseTime > maxResponseTime.get()) {
            maxResponseTime.set(responseTime);
        }
    }

    public void incrementCurrentConnections() {
        currentConnections.incrementAndGet();
    }

    public void decrementCurrentConnections() {
        currentConnections.decrementAndGet();
    }
}