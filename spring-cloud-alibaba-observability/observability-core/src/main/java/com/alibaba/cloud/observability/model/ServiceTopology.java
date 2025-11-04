package com.alibaba.cloud.observability.model;

import java.util.List;
import java.util.Map;

/**
 * 服务拓扑模型
 * 描述微服务之间的依赖关系和调用链
 */
public class ServiceTopology {
    private String serviceName;
    private String serviceId;
    private List<String> dependencies;
    private Map<String, List<String>> callChains;
    private Map<String, Double> serviceWeights;
    private long lastUpdatedTime;

    // 构造函数、getter和setter方法
    public ServiceTopology() {}

    public ServiceTopology(String serviceName, String serviceId) {
        this.serviceName = serviceName;
        this.serviceId = serviceId;
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public String getServiceId() {
        return serviceId;
    }

    public void setServiceId(String serviceId) {
        this.serviceId = serviceId;
    }

    public List<String> getDependencies() {
        return dependencies;
    }

    public void setDependencies(List<String> dependencies) {
        this.dependencies = dependencies;
    }

    public Map<String, List<String>> getCallChains() {
        return callChains;
    }

    public void setCallChains(Map<String, List<String>> callChains) {
        this.callChains = callChains;
    }

    public Map<String, Double> getServiceWeights() {
        return serviceWeights;
    }

    public void setServiceWeights(Map<String, Double> serviceWeights) {
        this.serviceWeights = serviceWeights;
    }

    public long getLastUpdatedTime() {
        return lastUpdatedTime;
    }

    public void setLastUpdatedTime(long lastUpdatedTime) {
        this.lastUpdatedTime = lastUpdatedTime;
    }
}