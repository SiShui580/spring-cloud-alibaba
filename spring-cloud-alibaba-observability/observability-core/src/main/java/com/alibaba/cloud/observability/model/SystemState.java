package com.alibaba.cloud.observability.model;

import java.util.Map;

/**
 * 系统状态模型
 * 表示微服务系统在某一时刻的整体状态，用于强化学习模型的输入
 */
public class SystemState {
    private ServiceTopology serviceTopology;
    private TrafficMetrics realTimeTraffic;
    private Map<String, TransactionChain> recentTransactions;
    private Map<String, Double> serviceHealthScores;
    private Map<String, Integer> activeConnections;
    private Map<String, Long> queueLengths;
    private long timestamp;

    // 构造函数
    public SystemState() {}

    // Getter和Setter方法
    public ServiceTopology getServiceTopology() {
        return serviceTopology;
    }

    public void setServiceTopology(ServiceTopology serviceTopology) {
        this.serviceTopology = serviceTopology;
    }

    public TrafficMetrics getRealTimeTraffic() {
        return realTimeTraffic;
    }

    public void setRealTimeTraffic(TrafficMetrics realTimeTraffic) {
        this.realTimeTraffic = realTimeTraffic;
    }

    public Map<String, TransactionChain> getRecentTransactions() {
        return recentTransactions;
    }

    public void setRecentTransactions(Map<String, TransactionChain> recentTransactions) {
        this.recentTransactions = recentTransactions;
    }

    public Map<String, Double> getServiceHealthScores() {
        return serviceHealthScores;
    }

    public void setServiceHealthScores(Map<String, Double> serviceHealthScores) {
        this.serviceHealthScores = serviceHealthScores;
    }

    public Map<String, Integer> getActiveConnections() {
        return activeConnections;
    }

    public void setActiveConnections(Map<String, Integer> activeConnections) {
        this.activeConnections = activeConnections;
    }

    public Map<String, Long> getQueueLengths() {
        return queueLengths;
    }

    public void setQueueLengths(Map<String, Long> queueLengths) {
        this.queueLengths = queueLengths;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}