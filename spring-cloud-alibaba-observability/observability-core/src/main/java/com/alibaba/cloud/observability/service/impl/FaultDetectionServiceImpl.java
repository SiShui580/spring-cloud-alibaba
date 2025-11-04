package com.alibaba.cloud.observability.service.impl;

import com.alibaba.cloud.observability.model.TransactionChain;
import com.alibaba.cloud.observability.service.DataCollectionService;
import com.alibaba.cloud.observability.service.FaultDetectionService;
import com.alibaba.cloud.observability.model.TransactionChain.TransactionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 故障检测服务实现类
 * 负责实时监测系统故障并进行智能定位
 */
@Service
public class FaultDetectionServiceImpl implements FaultDetectionService {
    private static final Logger logger = LoggerFactory.getLogger(FaultDetectionServiceImpl.class);

    @Autowired
    private DataCollectionService dataCollectionService;

    @Value("${spring.application.name:}")
    private String serviceName;

    // 故障检测阈值配置
    private Map<String, Object> detectionThresholds;
    // 服务依赖关系图缓存
    private Map<String, List<String>> serviceDependencyGraphCache;
    // 故障历史记录
    private List<Map<String, Object>> faultHistory;
    // 定时任务执行器
    private ScheduledExecutorService executorService;

    @PostConstruct
    public void init() {
        // 初始化故障检测阈值
        detectionThresholds = new ConcurrentHashMap<>();
        // 默认阈值配置
        detectionThresholds.put("errorRateThreshold", 0.05); // 错误率阈值5%
        detectionThresholds.put("rtThreshold", 2000L); // 响应时间阈值2秒
        detectionThresholds.put("blockedRateThreshold", 0.1); // 阻塞率阈值10%
        detectionThresholds.put("healthScoreThreshold", 0.6); // 健康得分阈值0.6
        detectionThresholds.put("consecutiveFailuresThreshold", 3); // 连续失败次数阈值3次

        // 初始化缓存
        serviceDependencyGraphCache = new ConcurrentHashMap<>();
        faultHistory = Collections.synchronizedList(new ArrayList<>());

        // 初始化定时任务，每10秒检测一次故障
        executorService = Executors.newSingleThreadScheduledExecutor();
        executorService.scheduleAtFixedRate(this::detectFaults, 0, 10, TimeUnit.SECONDS);

        logger.info("FaultDetectionServiceImpl initialized successfully");
    }

    @Override
    public Map<String, Map<String, Object>> detectFaults() {
        Map<String, Map<String, Object>> detectedFaults = new ConcurrentHashMap<>();

        try {
            // 获取当前系统状态数据
            var healthScores = dataCollectionService.calculateServiceHealthScores();
            var trafficMetrics = dataCollectionService.collectTrafficMetrics(null);
            var recentTransactions = dataCollectionService.collectRecentTransactions(60000); // 最近1分钟的事务

            // 检测每个服务的故障
            healthScores.forEach((service, score) -> {
                Map<String, Object> faultDetails = new HashMap<>();
                boolean hasFault = false;

                // 检查健康得分
                double healthScoreThreshold = (double) detectionThresholds.get("healthScoreThreshold");
                if (score < healthScoreThreshold) {
                    faultDetails.put("healthScore", score);
                    faultDetails.put("healthScoreThreshold", healthScoreThreshold);
                    hasFault = true;
                }

                // 检查错误率
                if (trafficMetrics != null && trafficMetrics.getRequestCount() > 0) {
                    double errorRate = (double) trafficMetrics.getFailureCount() / trafficMetrics.getRequestCount();
                    double errorRateThreshold = (double) detectionThresholds.get("errorRateThreshold");
                    if (errorRate > errorRateThreshold) {
                        faultDetails.put("errorRate", errorRate);
                        faultDetails.put("errorRateThreshold", errorRateThreshold);
                        hasFault = true;
                    }

                    // 检查响应时间
                    long rt = trafficMetrics.getRt();
                    long rtThreshold = (long) detectionThresholds.get("rtThreshold");
                    if (rt > rtThreshold) {
                        faultDetails.put("responseTime", rt);
                        faultDetails.put("responseTimeThreshold", rtThreshold);
                        hasFault = true;
                    }

                    // 检查阻塞率
                    double blockedRate = (double) trafficMetrics.getBlockedCount() / trafficMetrics.getRequestCount();
                    double blockedRateThreshold = (double) detectionThresholds.get("blockedRateThreshold");
                    if (blockedRate > blockedRateThreshold) {
                        faultDetails.put("blockedRate", blockedRate);
                        faultDetails.put("blockedRateThreshold", blockedRateThreshold);
                        hasFault = true;
                    }
                }

                // 检查连续失败次数
                long consecutiveFailuresThreshold = (long) detectionThresholds.get("consecutiveFailuresThreshold");
                long consecutiveFailures = countConsecutiveFailures(recentTransactions, service);
                if (consecutiveFailures >= consecutiveFailuresThreshold) {
                    faultDetails.put("consecutiveFailures", consecutiveFailures);
                    faultDetails.put("consecutiveFailuresThreshold", consecutiveFailuresThreshold);
                    hasFault = true;
                }

                if (hasFault) {
                    faultDetails.put("faultTime", System.currentTimeMillis());
                    faultDetails.put("serviceName", service);
                    detectedFaults.put(service, faultDetails);

                    // 记录故障历史
                    recordFaultHistory(faultDetails);

                    logger.warn("Detected fault in service {}: {}", service, faultDetails);
                }
            });
        } catch (Exception e) {
            logger.error("Failed to detect faults", e);
        }

        return detectedFaults;
    }

    @Override
    public Map<String, Object> locateRootCause(List<String> faultyServices, List<TransactionChain> transactionChains) {
        Map<String, Object> rootCauseAnalysis = new HashMap<>();

        if (faultyServices == null || faultyServices.isEmpty()) {
            rootCauseAnalysis.put("result", "No faulty services provided");
            return rootCauseAnalysis;
        }

        try {
            // 获取服务依赖关系图
            var dependencyGraph = getServiceDependencyGraph();

            // 统计每个服务在失败事务中的出现次数
            Map<String, Integer> failureCount = new HashMap<>();
            for (TransactionChain tx : transactionChains) {
                if (tx.getStatus() == TransactionStatus.ROLLED_BACK || 
                    tx.getStatus() == TransactionStatus.FAILED || 
                    tx.getStatus() == TransactionStatus.TIMEOUT) {
                    
                    tx.getParticipants().forEach(service -> {
                        failureCount.put(service, failureCount.getOrDefault(service, 0) + 1);
                    });
                }
            }

            // 找到出现次数最多的服务作为潜在根因
            Optional<Map.Entry<String, Integer>> rootCauseCandidate = failureCount.entrySet().stream()
                    .max(Map.Entry.comparingByValue());

            if (rootCauseCandidate.isPresent()) {
                String rootCauseService = rootCauseCandidate.get().getKey();
                int failureOccurrences = rootCauseCandidate.get().getValue();

                rootCauseAnalysis.put("rootCauseService", rootCauseService);
                rootCauseAnalysis.put("failureOccurrences", failureOccurrences);
                rootCauseAnalysis.put("faultyServices", faultyServices);
                rootCauseAnalysis.put("transactionCount", transactionChains.size());

                // 分析故障传播路径
                List<String> propagationPath = new ArrayList<>();
                for (String faultyService : faultyServices) {
                    if (dependencyGraph.containsKey(rootCauseService) && 
                        dependencyGraph.get(rootCauseService).contains(faultyService)) {
                        propagationPath.add(rootCauseService + " -> " + faultyService);
                    }
                }
                rootCauseAnalysis.put("propagationPath", propagationPath);

                logger.info("Root cause analysis completed: {}", rootCauseAnalysis);
            } else {
                rootCauseAnalysis.put("result", "No root cause found");
                rootCauseAnalysis.put("faultyServices", faultyServices);
                rootCauseAnalysis.put("transactionCount", transactionChains.size());
                logger.info("No root cause found for faulty services: {}", faultyServices);
            }
        } catch (Exception e) {
            logger.error("Failed to locate root cause", e);
            rootCauseAnalysis.put("result", "Error occurred during root cause analysis");
            rootCauseAnalysis.put("errorMessage", e.getMessage());
        }

        return rootCauseAnalysis;
    }

    @Override
    public Map<String, Double> predictPotentialFaults(long timeWindow) {
        Map<String, Double> potentialFaults = new ConcurrentHashMap<>();

        try {
            // 获取当前系统状态
            var healthScores = dataCollectionService.calculateServiceHealthScores();
            var trafficMetrics = dataCollectionService.collectTrafficMetrics(null);
            var recentTransactions = dataCollectionService.collectRecentTransactions(timeWindow);

            // 计算每个服务的故障概率
            healthScores.forEach((service, score) -> {
                double faultProbability = 0.0;

                // 基于健康得分计算基础概率
                faultProbability += (1.0 - score) * 0.4;

                // 基于错误率计算概率
                if (trafficMetrics != null && trafficMetrics.getRequestCount() > 0) {
                    double errorRate = (double) trafficMetrics.getFailureCount() / trafficMetrics.getRequestCount();
                    faultProbability += errorRate * 0.3;

                    // 基于响应时间计算概率
                    long rt = trafficMetrics.getRt();
                    long rtThreshold = (long) detectionThresholds.get("rtThreshold");
                    if (rt > rtThreshold) {
                        faultProbability += (double) (rt - rtThreshold) / rt * 0.2;
                    }
                }

                // 基于最近事务失败率计算概率
                long failedTransactions = recentTransactions.values().stream()
                        .filter(tx -> tx.getParticipants().contains(service) && 
                                    (tx.getStatus() == TransactionStatus.ROLLED_BACK || 
                                     tx.getStatus() == TransactionStatus.FAILED || 
                                     tx.getStatus() == TransactionStatus.TIMEOUT))
                        .count();

                if (!recentTransactions.isEmpty()) {
                    double transactionFailureRate = (double) failedTransactions / recentTransactions.size();
                    faultProbability += transactionFailureRate * 0.1;
                }

                // 确保概率在0到1之间
                faultProbability = Math.min(1.0, Math.max(0.0, faultProbability));
                potentialFaults.put(service, faultProbability);
            });

            logger.debug("Potential fault prediction completed: {}", potentialFaults);
        } catch (Exception e) {
            logger.error("Failed to predict potential faults", e);
        }

        return potentialFaults;
    }

    @Override
    public Map<String, List<String>> getServiceDependencyGraph() {
        if (!serviceDependencyGraphCache.isEmpty()) {
            return serviceDependencyGraphCache;
        }

        try {
            // 从数据收集服务获取服务拓扑
            var serviceTopology = dataCollectionService.collectServiceTopology();
            if (serviceTopology != null && serviceTopology.getDependencies() != null) {
                // 简化处理：使用服务拓扑的依赖关系作为服务依赖图
                Map<String, List<String>> dependencyGraph = new HashMap<>();
                dependencyGraph.put(serviceTopology.getServiceName(), serviceTopology.getDependencies());
                serviceDependencyGraphCache = dependencyGraph;
                return dependencyGraph;
            }
        } catch (Exception e) {
            logger.error("Failed to get service dependency graph", e);
        }

        // 如果获取失败，返回空的依赖图
        return Collections.emptyMap();
    }

    @Override
    public Map<String, Object> monitorServiceHealth(String serviceName) {
        Map<String, Object> healthInfo = new HashMap<>();

        try {
            // 获取服务健康得分
            var healthScores = dataCollectionService.calculateServiceHealthScores();
            Double healthScore = healthScores.get(serviceName);
            healthInfo.put("healthScore", healthScore != null ? healthScore : 0.0);

            // 获取服务流量指标
            var trafficMetrics = dataCollectionService.collectTrafficMetrics(serviceName);
            if (trafficMetrics != null) {
                healthInfo.put("requestCount", trafficMetrics.getRequestCount());
                healthInfo.put("successCount", trafficMetrics.getSuccessCount());
                healthInfo.put("failureCount", trafficMetrics.getFailureCount());
                healthInfo.put("responseTime", trafficMetrics.getRt());
                healthInfo.put("qps", trafficMetrics.getQps());
                healthInfo.put("blockedCount", trafficMetrics.getBlockedCount());

                // 计算错误率
                if (trafficMetrics.getRequestCount() > 0) {
                    double errorRate = (double) trafficMetrics.getFailureCount() / trafficMetrics.getRequestCount();
                    healthInfo.put("errorRate", errorRate);
                } else {
                    healthInfo.put("errorRate", 0.0);
                }
            }

            // 获取服务活跃连接数和队列长度
            var activeConnections = dataCollectionService.collectActiveConnections();
            healthInfo.put("activeConnections", activeConnections.getOrDefault(serviceName, 0));

            var queueLengths = dataCollectionService.collectQueueLengths();
            healthInfo.put("queueLength", queueLengths.getOrDefault(serviceName, 0L));

            // 检查是否存在故障
            var detectedFaults = detectFaults();
            healthInfo.put("hasFault", detectedFaults.containsKey(serviceName));

            logger.debug("Service health monitoring completed for {}: {}", serviceName, healthInfo);
        } catch (Exception e) {
            logger.error("Failed to monitor service health for {}", serviceName, e);
            healthInfo.put("error", "Failed to monitor service health");
            healthInfo.put("errorMessage", e.getMessage());
        }

        return healthInfo;
    }

    @Override
    public void setDetectionThresholds(Map<String, Object> thresholds) {
        if (thresholds != null && !thresholds.isEmpty()) {
            detectionThresholds.putAll(thresholds);
            logger.info("Updated detection thresholds: {}", detectionThresholds);
        }
    }

    @Override
    public Map<String, Object> getDetectionThresholds() {
        return new HashMap<>(detectionThresholds);
    }

    /**
     * 统计服务的连续失败次数
     */
    private long countConsecutiveFailures(Map<String, TransactionChain> transactions, String serviceName) {
        long consecutiveFailures = 0;

        // 将事务按时间倒序排列
        List<TransactionChain> sortedTransactions = transactions.values().stream()
                .filter(tx -> tx.getParticipants().contains(serviceName))
                .sorted(Comparator.comparingLong(TransactionChain::getStartTime).reversed())
                .collect(Collectors.toList());

        // 统计连续失败的事务数
        for (TransactionChain tx : sortedTransactions) {
            if (tx.getStatus() == TransactionStatus.ROLLED_BACK || 
                tx.getStatus() == TransactionStatus.FAILED || 
                tx.getStatus() == TransactionStatus.TIMEOUT) {
                consecutiveFailures++;
            } else {
                break; // 遇到成功的事务，停止统计
            }
        }

        return consecutiveFailures;
    }

    /**
     * 记录故障历史
     */
    private void recordFaultHistory(Map<String, Object> faultDetails) {
        Map<String, Object> faultRecord = new HashMap<>(faultDetails);
        faultRecord.put("recordTime", System.currentTimeMillis());

        // 保留最近100条故障记录
        if (faultHistory.size() >= 100) {
            faultHistory.remove(0);
        }
        faultHistory.add(faultRecord);
    }
}