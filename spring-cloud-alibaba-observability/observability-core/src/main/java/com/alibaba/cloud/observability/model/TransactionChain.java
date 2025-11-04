package com.alibaba.cloud.observability.model;

import java.util.List;
import java.util.Map;

/**
 * 事务链路模型
 * 收集Seata事务的执行情况，用于AI分析和优化事务策略
 */
public class TransactionChain {
    public enum TransactionStatus {
        STARTED, COMMITTED, ROLLED_BACK, TIMEOUT, FAILED
    }

    private String transactionId;
    private TransactionStatus status;
    private String serviceName;
    private long startTime;
    private long endTime;
    private long duration;
    private List<String> participants;
    private List<String> failedServices;
    private String isolationLevel;
    private int retries;
    private Map<String, Object> extendedInfo;

    // 构造函数
    public TransactionChain() {}

    public TransactionChain(String transactionId, String serviceName, long startTime) {
        this.transactionId = transactionId;
        this.serviceName = serviceName;
        this.startTime = startTime;
        this.status = TransactionStatus.STARTED;
    }

    // Getter和Setter方法
    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public void setStatus(TransactionStatus status) {
        this.status = status;
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    public long getEndTime() {
        return endTime;
    }

    public void setEndTime(long endTime) {
        this.endTime = endTime;
        this.duration = endTime - startTime;
    }

    public long getDuration() {
        return duration;
    }

    public List<String> getParticipants() {
        return participants;
    }

    public void setParticipants(List<String> participants) {
        this.participants = participants;
    }

    public List<String> getFailedServices() {
        return failedServices;
    }

    public void setFailedServices(List<String> failedServices) {
        this.failedServices = failedServices;
    }

    public String getIsolationLevel() {
        return isolationLevel;
    }

    public void setIsolationLevel(String isolationLevel) {
        this.isolationLevel = isolationLevel;
    }

    public int getRetries() {
        return retries;
    }

    public void setRetries(int retries) {
        this.retries = retries;
    }

    public Map<String, Object> getExtendedInfo() {
        return extendedInfo;
    }

    public void setExtendedInfo(Map<String, Object> extendedInfo) {
        this.extendedInfo = extendedInfo;
    }
}