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

package com.alibaba.cloud.smartdispatcher.predictor;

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
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Predictor for service congestion risk.
 *
 * @author yourname
 */
@Component
public class CongestionPredictor {

    private final ServiceTopologyService serviceTopologyService;
    private final MetricsCollector metricsCollector;
    private final ChatClient chatClient;
    private final Map<String, CongestionPrediction> congestionPredictions = new ConcurrentHashMap<>();

    @Autowired
    public CongestionPredictor(ServiceTopologyService serviceTopologyService,
                              MetricsCollector metricsCollector,
                              ChatClient chatClient) {
        this.serviceTopologyService = serviceTopologyService;
        this.metricsCollector = metricsCollector;
        this.chatClient = chatClient;
    }

    /**
     * Predict congestion risk for all services.
     */
    @Scheduled(fixedRate = 30000) // Run every 30 seconds
    public void predictCongestionRisk() {
        ServiceTopology topology = serviceTopologyService.getFullServiceTopology();
        List<String> services = topology.getServices().keySet().stream().toList();

        for (String serviceName : services) {
            predictCongestionRiskForService(serviceName);
        }
    }

    /**
     * Predict congestion risk for a specific service.
     *
     * @param serviceName service name
     * @return congestion prediction
     */
    public CongestionPrediction predictCongestionRiskForService(String serviceName) {
        ServiceMetrics serviceMetrics = metricsCollector.getServiceMetrics(serviceName);

        if (serviceMetrics == null) {
            CongestionPrediction prediction = new CongestionPrediction(serviceName, RiskLevel.LOW, 0.0, "No metrics available");
            congestionPredictions.put(serviceName, prediction);
            return prediction;
        }

        // Prepare input data for AI model
        String input = prepareAiInput(serviceName, serviceMetrics);

        // Create prompt template
        String promptTemplate = """
            You are an AI service monitoring expert. Given the following service metrics, predict the congestion risk level
            and probability for the next 5 minutes.

            Service Name: {serviceName}
            Current Time: {currentTime}
            Metrics:
            - QPS: {qps}
            - Average Response Time (ms): {avgRt}
            - Max Response Time (ms): {maxRt}
            - Total Requests: {totalRequests}
            - Failed Requests: {failedRequests}
            - Blocked Requests: {blockedRequests}

            Please return your response in the following JSON format:
            {{
                "serviceName": "{serviceName}",
                "riskLevel": "LOW" | "MEDIUM" | "HIGH" | "CRITICAL",
                "riskProbability": 0.0 to 1.0,
                "predictionReason": "Brief explanation of the prediction"
            }}

            Make sure the JSON is valid and properly formatted.
        """;

        // Create prompt
        Prompt prompt = new PromptTemplate(promptTemplate)
                .create(Map.of(
                        "serviceName", serviceName,
                        "currentTime", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                        "qps", serviceMetrics.getQps(),
                        "avgRt", serviceMetrics.getAverageResponseTime(),
                        "maxRt", serviceMetrics.getMaxResponseTime(),
                        "totalRequests", serviceMetrics.getTotalRequests(),
                        "failedRequests", serviceMetrics.getFailedRequests(),
                        "blockedRequests", serviceMetrics.getBlockedRequests()
                ));

        // Get response from AI model
        ChatResponse response = chatClient.call(prompt);
        String predictionJson = response.getResult().getOutput().getContent().trim();

        // Parse JSON response
        CongestionPrediction prediction = parsePredictionJson(predictionJson);

        // Store prediction
        congestionPredictions.put(serviceName, prediction);

        return prediction;
    }

    /**
     * Get the latest congestion prediction for a service.
     *
     * @param serviceName service name
     * @return latest congestion prediction
     */
    public CongestionPrediction getLatestPrediction(String serviceName) {
        return congestionPredictions.get(serviceName);
    }

    /**
     * Get all latest congestion predictions.
     *
     * @return map of service names to their latest predictions
     */
    public Map<String, CongestionPrediction> getAllLatestPredictions() {
        return congestionPredictions;
    }

    /**
     * Prepare input data for AI model.
     *
     * @param serviceName service name
     * @param serviceMetrics service metrics
     * @return prepared input string
     */
    private String prepareAiInput(String serviceName, ServiceMetrics serviceMetrics) {
        StringBuilder inputBuilder = new StringBuilder();

        inputBuilder.append("Service Name: ").append(serviceName).append("\n");
        inputBuilder.append("Current Time: ").append(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)).append("\n");
        inputBuilder.append("Metrics: ").append("\n");
        inputBuilder.append("- QPS: ").append(serviceMetrics.getQps()).append("\n");
        inputBuilder.append("- Average Response Time (ms): ").append(serviceMetrics.getAverageResponseTime()).append("\n");
        inputBuilder.append("- Max Response Time (ms): ").append(serviceMetrics.getMaxResponseTime()).append("\n");
        inputBuilder.append("- Total Requests: ").append(serviceMetrics.getTotalRequests()).append("\n");
        inputBuilder.append("- Failed Requests: ").append(serviceMetrics.getFailedRequests()).append("\n");
        inputBuilder.append("- Blocked Requests: ").append(serviceMetrics.getBlockedRequests()).append("\n");

        return inputBuilder.toString();
    }

    /**
     * Parse prediction JSON string into CongestionPrediction object.
     *
     * @param predictionJson JSON string
     * @return CongestionPrediction object
     */
    private CongestionPrediction parsePredictionJson(String predictionJson) {
        try {
            // Use a simple JSON parser (you may want to use a more robust library in production)
            predictionJson = predictionJson.replaceAll("\\s+", "");
            predictionJson = predictionJson.substring(predictionJson.indexOf('{'), predictionJson.lastIndexOf('}') + 1);

            String serviceName = extractValue(predictionJson, "serviceName");
            String riskLevelStr = extractValue(predictionJson, "riskLevel");
            String riskProbabilityStr = extractValue(predictionJson, "riskProbability");
            String predictionReason = extractValue(predictionJson, "predictionReason");

            RiskLevel riskLevel = RiskLevel.valueOf(riskLevelStr.toUpperCase());
            double riskProbability = Double.parseDouble(riskProbabilityStr);

            return new CongestionPrediction(serviceName, riskLevel, riskProbability, predictionReason);
        } catch (Exception e) {
            // Fallback to default prediction if parsing fails
            return new CongestionPrediction("unknown-service", RiskLevel.LOW, 0.0, "Prediction parsing failed: " + e.getMessage());
        }
    }

    /**
     * Extract value from JSON string for a given key.
     *
     * @param json JSON string
     * @param key key name
     * @return value string
     */
    private String extractValue(String json, String key) {
        String searchKey = "\"" + key + "\":";
        int startIndex = json.indexOf(searchKey) + searchKey.length();
        int endIndex;

        // Check if value is a string (wrapped in quotes)
        if (json.charAt(startIndex) == '\"') {
            startIndex++;
            endIndex = json.indexOf('\"', startIndex);
        } else {
            // Value is a number or boolean
            endIndex = json.indexOf(',', startIndex);
            if (endIndex == -1) {
                endIndex = json.length();
            }
        }

        return json.substring(startIndex, endIndex);
    }

    /**
     * Class representing congestion prediction.
     */
    public static class CongestionPrediction {
        private final String serviceName;
        private final RiskLevel riskLevel;
        private final double riskProbability;
        private final String predictionReason;
        private final LocalDateTime predictionTime;

        public CongestionPrediction(String serviceName, RiskLevel riskLevel, double riskProbability, String predictionReason) {
            this.serviceName = serviceName;
            this.riskLevel = riskLevel;
            this.riskProbability = riskProbability;
            this.predictionReason = predictionReason;
            this.predictionTime = LocalDateTime.now();
        }

        public String getServiceName() {
            return serviceName;
        }

        public RiskLevel getRiskLevel() {
            return riskLevel;
        }

        public double getRiskProbability() {
            return riskProbability;
        }

        public String getPredictionReason() {
            return predictionReason;
        }

        public LocalDateTime getPredictionTime() {
            return predictionTime;
        }
    }

    /**
     * Enum representing risk levels.
     */
    public enum RiskLevel {
        LOW, MEDIUM, HIGH, CRITICAL
    }
}