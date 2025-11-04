package com.alibaba.cloud.observability.model;

import java.util.Map;

/**
 * 强化学习动作模型
 * 定义系统可以执行的优化操作
 */
public class Action {
    public enum ActionType {
        ADJUST_LOAD_BALANCE_WEIGHTS, // 调整负载均衡权重
        MODIFY_CIRCUIT_BREAKER_THRESHOLDS, // 修改熔断阈值
        CHANGE_TRANSACTION_ISOLATION_LEVEL, // 变更事务隔离级别
        SCALE_SERVICE_INSTANCES, // 弹性伸缩服务实例
        RECOVER_FAILED_SERVICE, // 恢复故障服务
        OPTIMIZE_TRANSACTION_TIMEOUT, // 优化事务超时时间
        ROUTE_TRAFFIC, // 流量路由调整
        OTHER // 其他操作
    }

    private ActionType type;
    private String targetService;
    private Map<String, Object> parameters;
    private double reward; // 该动作带来的奖励值

    // 构造函数
    public Action() {}

    public Action(ActionType type, String targetService) {
        this.type = type;
        this.targetService = targetService;
    }

    // Getter和Setter方法
    public ActionType getType() {
        return type;
    }

    public void setType(ActionType type) {
        this.type = type;
    }

    public String getTargetService() {
        return targetService;
    }

    public void setTargetService(String targetService) {
        this.targetService = targetService;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }

    public void setParameters(Map<String, Object> parameters) {
        this.parameters = parameters;
    }

    public double getReward() {
        return reward;
    }

    public void setReward(double reward) {
        this.reward = reward;
    }
}