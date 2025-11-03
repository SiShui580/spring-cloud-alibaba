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

package com.alibaba.cloud.smartdispatcher.autoscaler;

import com.alibaba.cloud.smartdispatcher.model.ServiceInstance;
import com.alibaba.cloud.smartdispatcher.model.ServiceTopology;
import com.alibaba.cloud.smartdispatcher.predictor.CongestionPredictor;
import com.alibaba.cloud.smartdispatcher.topology.ServiceTopologyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Auto scaler for automatically scaling services based on congestion predictions.
 *
 * @author yourname
 */
@Component
public class AutoScaler {

    private final ServiceTopologyService serviceTopologyService;
    private final CongestionPredictor congestionPredictor;
    private final Map<String, List<ScalingAction>> scalingHistory = new ConcurrentHashMap<>();

    @Value("${spring.cloud.smart-dispatcher.autoscaler.enabled:true}")
    private boolean enabled;

    @Value("${spring.cloud.smart-dispatcher.autoscaler.min-instances:1}")
    private int minInstances;

    @Value("${spring.cloud.smart-dispatcher.autoscaler.max-instances:10}")
    private int maxInstances;

    @Value("${spring.cloud.smart-dispatcher.autoscaler.scale-up-factor:2}")
    private int scaleUpFactor;

    @Value("${spring.cloud.smart-dispatcher.autoscaler.scale-down-factor:0.5}")
    private double scaleDownFactor;

    @Value("${spring.cloud.smart-dispatcher.autoscaler.cool-down-period:60000}")
    private long coolDownPeriod;

    @Autowired
    public AutoScaler(ServiceTopologyService serviceTopologyService,
                     CongestionPredictor congestionPredictor) {
        this.serviceTopologyService = serviceTopologyService;
        this.congestionPredictor = congestionPredictor;
    }

    /**
     * Check all services and perform scaling actions if needed.
     */
    @Scheduled(fixedRate = 60000) // Run every 60 seconds
    public void checkAndScaleServices() {
        if (!enabled) {
            return;
        }

        ServiceTopology topology = serviceTopologyService.getFullServiceTopology();
        Map<String, CongestionPredictor.CongestionPrediction> predictions = congestionPredictor.getAllLatestPredictions();

        for (String serviceName : topology.getServices().keySet()) {
            CongestionPredictor.CongestionPrediction prediction = predictions.get(serviceName);
            if (prediction != null) {
                checkAndScaleService(serviceName, prediction);
            }
        }
    }

    /**
     * Check a specific service and perform scaling action if needed.
     *
     * @param serviceName service name
     * @param prediction congestion prediction
     */
    public void checkAndScaleService(String serviceName, CongestionPredictor.CongestionPrediction prediction) {
        if (!enabled) {
            return;
        }

        ServiceTopology topology = serviceTopologyService.getFullServiceTopology();
        List<ServiceInstance> instances = topology.getServiceInstances(serviceName);

        if (instances.isEmpty()) {
            return;
        }

        int currentInstanceCount = instances.size();
        int desiredInstanceCount = currentInstanceCount;

        // Check if we can scale up or down based on prediction
        switch (prediction.getRiskLevel()) {
            case HIGH, CRITICAL -> {
                // Scale up if risk is high or critical
                desiredInstanceCount = (int) (currentInstanceCount * scaleUpFactor);
                desiredInstanceCount = Math.min(desiredInstanceCount, maxInstances);
            }
            case LOW -> {
                // Scale down if risk is low
                desiredInstanceCount = (int) (currentInstanceCount * scaleDownFactor);
                desiredInstanceCount = Math.max(desiredInstanceCount, minInstances);
            }
            case MEDIUM -> {
                // No scaling for medium risk
                return;
            }
        }

        // Check if scaling is needed
        if (desiredInstanceCount != currentInstanceCount) {
            // Check cool-down period
            if (!canScaleService(serviceName)) {
                return;
            }

            // Perform scaling
            performScalingAction(serviceName, currentInstanceCount, desiredInstanceCount, prediction);
        }
    }

    /**
     * Perform scaling action for a service.
     *
     * @param serviceName service name
     * @param currentCount current instance count
     * @param desiredCount desired instance count
     * @param prediction congestion prediction
     */
    private void performScalingAction(String serviceName, int currentCount, int desiredCount,
                                     CongestionPredictor.CongestionPrediction prediction) {
        String actionType = desiredCount > currentCount ? "SCALE_UP" : "SCALE_DOWN";
        int instanceChange = Math.abs(desiredCount - currentCount);

        // Record scaling action
        ScalingAction scalingAction = new ScalingAction(
                serviceName,
                actionType,
                currentCount,
                desiredCount,
                instanceChange,
                prediction.getRiskLevel().name(),
                prediction.getRiskProbability(),
                prediction.getPredictionReason()
        );

        scalingHistory.computeIfAbsent(serviceName, k -> new ArrayList<>()).add(scalingAction);

        // In a real implementation, you would call your cloud provider's API or container orchestrator API here
        // For example: Kubernetes API, AWS Auto Scaling API, Alibaba Cloud ECS API, etc.
        
        // Simulate scaling action
        simulateScalingAction(serviceName, currentCount, desiredCount);

        // Log scaling action
        System.out.printf("[AutoScaler] %s: %s from %d to %d instances due to %s risk (probability: %.2f). Reason: %s%n",
                LocalDateTime.now(), actionType, currentCount, desiredCount, prediction.getRiskLevel(),
                prediction.getRiskProbability(), prediction.getPredictionReason());
    }

    /**
     * Simulate scaling action for testing purposes.
     *
     * @param serviceName service name
     * @param currentCount current instance count
     * @param desiredCount desired instance count
     */
    private void simulateScalingAction(String serviceName, int currentCount, int desiredCount) {
        // In a real implementation, this would interact with your infrastructure to add/remove instances
        // For this example, we'll just sleep for a short time to simulate the scaling process
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Check if a service can be scaled (cool-down period check).
     *
     * @param serviceName service name
     * @return true if service can be scaled, false otherwise
     */
    private boolean canScaleService(String serviceName) {
        List<ScalingAction> history = scalingHistory.get(serviceName);

        if (history == null || history.isEmpty()) {
            return true;
        }

        ScalingAction lastAction = history.get(history.size() - 1);
        long timeSinceLastAction = System.currentTimeMillis() - lastAction.getTimestamp();

        return timeSinceLastAction >= coolDownPeriod;
    }

    /**
     * Get scaling history for a service.
     *
     * @param serviceName service name
     * @return list of scaling actions
     */
    public List<ScalingAction> getScalingHistory(String serviceName) {
        return scalingHistory.getOrDefault(serviceName, new ArrayList<>());
    }

    /**
     * Get all scaling history.
     *
     * @return map of service names to their scaling history
     */
    public Map<String, List<ScalingAction>> getAllScalingHistory() {
        return scalingHistory;
    }

    /**
     * Class representing a scaling action.
     */
    public static class ScalingAction {
        private final String serviceName;
        private final String actionType;
        private final int currentInstanceCount;
        private final int desiredInstanceCount;
        private final int instanceChange;
        private final String riskLevel;
        private final double riskProbability;
        private final String reason;
        private final long timestamp;

        public ScalingAction(String serviceName, String actionType, int currentInstanceCount,
                           int desiredInstanceCount, int instanceChange, String riskLevel,
                           double riskProbability, String reason) {
            this.serviceName = serviceName;
            this.actionType = actionType;
            this.currentInstanceCount = currentInstanceCount;
            this.desiredInstanceCount = desiredInstanceCount;
            this.instanceChange = instanceChange;
            this.riskLevel = riskLevel;
            this.riskProbability = riskProbability;
            this.reason = reason;
            this.timestamp = System.currentTimeMillis();
        }

        // Getters

        public String getServiceName() {
            return serviceName;
        }

        public String getActionType() {
            return actionType;
        }

        public int getCurrentInstanceCount() {
            return currentInstanceCount;
        }

        public int getDesiredInstanceCount() {
            return desiredInstanceCount;
        }

        public int getInstanceChange() {
            return instanceChange;
        }

        public String getRiskLevel() {
            return riskLevel;
        }

        public double getRiskProbability() {
            return riskProbability;
        }

        public String getReason() {
            return reason;
        }

        public long getTimestamp() {
            return timestamp;
        }
    }
}