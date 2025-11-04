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

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Properties for Smart Dispatcher module.
 *
 * @author yourname
 */
@ConfigurationProperties(prefix = "spring.cloud.smart-dispatcher")
public class SmartDispatcherProperties {

    /**
     * Whether smart dispatcher is enabled.
     */
    private boolean enabled = true;

    /**
     * Service topology properties.
     */
    private final Topology topology = new Topology();

    /**
     * Metrics properties.
     */
    private final Metrics metrics = new Metrics();

    /**
     * AI properties.
     */
    private final Ai ai = new Ai();

    /**
     * Auto scaler properties.
     */
    private final AutoScaler autoScaler = new AutoScaler();

    /**
     * Seata properties.
     */
    private final Seata seata = new Seata();

    // Getters and setters

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Topology getTopology() {
        return topology;
    }

    public Metrics getMetrics() {
        return metrics;
    }

    public Ai getAi() {
        return ai;
    }

    public AutoScaler getAutoScaler() {
        return autoScaler;
    }

    public Seata getSeata() {
        return seata;
    }

    /**
     * Service topology properties.
     */
    public static class Topology {

        /**
         * Whether service topology collection is enabled.
         */
        private boolean enabled = true;

        /**
         * Interval for refreshing service topology in milliseconds.
         */
        private long refreshInterval = 30000;

        /**
         * Whether to use cached topology when refreshing fails.
         */
        private boolean useCachedTopologyOnFailure = true;

        // Getters and setters

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getRefreshInterval() {
            return refreshInterval;
        }

        public void setRefreshInterval(long refreshInterval) {
            this.refreshInterval = refreshInterval;
        }

        public boolean isUseCachedTopologyOnFailure() {
            return useCachedTopologyOnFailure;
        }

        public void setUseCachedTopologyOnFailure(boolean useCachedTopologyOnFailure) {
            this.useCachedTopologyOnFailure = useCachedTopologyOnFailure;
        }
    }

    /**
     * Metrics properties.
     */
    public static class Metrics {

        /**
         * Whether metrics collection is enabled.
         */
        private boolean enabled = true;

        /**
         * Interval for collecting metrics in milliseconds.
         */
        private long collectionInterval = 10000;

        /**
         * Whether to expose metrics via actuator.
         */
        private boolean exposeViaActuator = true;

        // Getters and setters

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getCollectionInterval() {
            return collectionInterval;
        }

        public void setCollectionInterval(long collectionInterval) {
            this.collectionInterval = collectionInterval;
        }

        public boolean isExposeViaActuator() {
            return exposeViaActuator;
        }

        public void setExposeViaActuator(boolean exposeViaActuator) {
            this.exposeViaActuator = exposeViaActuator;
        }
    }

    /**
     * AI properties.
     */
    public static class Ai {

        /**
         * Whether AI features are enabled.
         */
        private boolean enabled = true;

        /**
         * AI model endpoint URL.
         */
        private String modelEndpoint;

        /**
         * AI model API key.
         */
        private String apiKey;

        /**
         * AI model name.
         */
        private String modelName = "gpt-4";

        /**
         * Temperature parameter for AI model.
         */
        private double temperature = 0.1;

        /**
         * Maximum tokens for AI model response.
         */
        private int maxTokens = 100;

        // Getters and setters

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getModelEndpoint() {
            return modelEndpoint;
        }

        public void setModelEndpoint(String modelEndpoint) {
            this.modelEndpoint = modelEndpoint;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModelName() {
            return modelName;
        }

        public void setModelName(String modelName) {
            this.modelName = modelName;
        }

        public double getTemperature() {
            return temperature;
        }

        public void setTemperature(double temperature) {
            this.temperature = temperature;
        }

        public int getMaxTokens() {
            return maxTokens;
        }

        public void setMaxTokens(int maxTokens) {
            this.maxTokens = maxTokens;
        }
    }

    /**
     * Auto scaler properties.
     */
    public static class AutoScaler {

        /**
         * Whether auto scaler is enabled.
         */
        private boolean enabled = true;

        /**
         * Minimum number of instances for each service.
         */
        private int minInstances = 1;

        /**
         * Maximum number of instances for each service.
         */
        private int maxInstances = 10;

        /**
         * Scale up factor (e.g., 2 means double the instances).
         */
        private int scaleUpFactor = 2;

        /**
         * Scale down factor (e.g., 0.5 means halve the instances).
         */
        private double scaleDownFactor = 0.5;

        /**
         * Cool-down period in milliseconds between scaling actions.
         */
        private long coolDownPeriod = 60000;

        /**
         * Risk level threshold for scaling up.
         */
        private String scaleUpThreshold = "HIGH";

        /**
         * Risk level threshold for scaling down.
         */
        private String scaleDownThreshold = "LOW";

        // Getters and setters

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getMinInstances() {
            return minInstances;
        }

        public void setMinInstances(int minInstances) {
            this.minInstances = minInstances;
        }

        public int getMaxInstances() {
            return maxInstances;
        }

        public void setMaxInstances(int maxInstances) {
            this.maxInstances = maxInstances;
        }

        public int getScaleUpFactor() {
            return scaleUpFactor;
        }

        public void setScaleUpFactor(int scaleUpFactor) {
            this.scaleUpFactor = scaleUpFactor;
        }

        public double getScaleDownFactor() {
            return scaleDownFactor;
        }

        public void setScaleDownFactor(double scaleDownFactor) {
            this.scaleDownFactor = scaleDownFactor;
        }

        public long getCoolDownPeriod() {
            return coolDownPeriod;
        }

        public void setCoolDownPeriod(long coolDownPeriod) {
            this.coolDownPeriod = coolDownPeriod;
        }

        public String getScaleUpThreshold() {
            return scaleUpThreshold;
        }

        public void setScaleUpThreshold(String scaleUpThreshold) {
            this.scaleUpThreshold = scaleUpThreshold;
        }

        public String getScaleDownThreshold() {
            return scaleDownThreshold;
        }

        public void setScaleDownThreshold(String scaleDownThreshold) {
            this.scaleDownThreshold = scaleDownThreshold;
        }
    }

    /**
     * Seata properties.
     */
    public static class Seata {

        /**
         * Whether Seata optimization is enabled.
         */
        private boolean enabled = true;

        /**
         * Whether to optimize transaction routing.
         */
        private boolean optimizeRouting = true;

        /**
         * Whether to predict transaction timeout.
         */
        private boolean predictTimeout = true;

        /**
         * Whether to optimize retry policy.
         */
        private boolean optimizeRetryPolicy = true;

        /**
         * Whether to suggest transaction splitting.
         */
        private boolean suggestTransactionSplitting = true;

        // Getters and setters

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isOptimizeRouting() {
            return optimizeRouting;
        }

        public void setOptimizeRouting(boolean optimizeRouting) {
            this.optimizeRouting = optimizeRouting;
        }

        public boolean isPredictTimeout() {
            return predictTimeout;
        }

        public void setPredictTimeout(boolean predictTimeout) {
            this.predictTimeout = predictTimeout;
        }

        public boolean isOptimizeRetryPolicy() {
            return optimizeRetryPolicy;
        }

        public void setOptimizeRetryPolicy(boolean optimizeRetryPolicy) {
            this.optimizeRetryPolicy = optimizeRetryPolicy;
        }

        public boolean isSuggestTransactionSplitting() {
            return suggestTransactionSplitting;
        }

        public void setSuggestTransactionSplitting(boolean suggestTransactionSplitting) {
            this.suggestTransactionSplitting = suggestTransactionSplitting;
        }
    }
}