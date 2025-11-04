package com.alibaba.cloud.observability.model;

import java.util.Map;

/**
 * 流量指标模型
 * 收集Sentinel监控的流量数据，用于AI分析和决策
 */
public class TrafficMetrics {
    private String serviceName;
    private String resourceName; // 接口或资源名称
    private long timestamp; // 时间戳（毫秒）
    private long requestCount; // 请求总数
    private long successCount; // 成功数
    private long failureCount; // 失败数
    private long rt; // 平均响应时间（毫秒）
    private long qps; // 每秒请求数
    private long tps; // 每秒事务数
    private long blockedCount; // 被限流/熔断的请求数
    private Map<String, Object> extendedMetrics; // 扩展指标，如按来源IP的统计

    // 构造函数
    public TrafficMetrics() {}

    public TrafficMetrics(String serviceName, String resourceName, long timestamp) {
        this.serviceName = serviceName;
        this.resourceName = resourceName;
        this.timestamp = timestamp;
    }

    // Getter和Setter方法
    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public String getResourceName() {
        return resourceName;
    }

    public void setResourceName(String resourceName) {
        this.resourceName = resourceName;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public long getRequestCount() {
        return requestCount;
    }

    public void setRequestCount(long requestCount) {
        this.requestCount = requestCount;
    }

    public long getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(long successCount) {
        this.successCount = successCount;
    }

    public long getFailureCount() {
        return failureCount;
    }

    public void setFailureCount(long failureCount) {
        this.failureCount = failureCount;
    }

    public long getRt() {
        return rt;
    }

    public void setRt(long rt) {
        this.rt = rt;
    }

    public long getQps() {
        return qps;
    }

    public void setQps(long qps) {
        this.qps = qps;
    }

    public long getTps() {
        return tps;
    }

    public void setTps(long tps) {
        this.tps = tps;
    }

    public long getBlockedCount() {
        return blockedCount;
    }

    public void setBlockedCount(long blockedCount) {
        this.blockedCount = blockedCount;
    }

    public Map<String, Object> getExtendedMetrics() {
        return extendedMetrics;
    }

    public void setExtendedMetrics(Map<String, Object> extendedMetrics) {
        this.extendedMetrics = extendedMetrics;
    }
}