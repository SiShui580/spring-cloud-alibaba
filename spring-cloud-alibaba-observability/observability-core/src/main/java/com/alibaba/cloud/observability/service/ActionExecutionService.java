package com.alibaba.cloud.observability.service;

import com.alibaba.cloud.observability.model.Action;

/**
 * 动作执行服务接口
 * 负责执行强化学习模型生成的优化动作
 */
public interface ActionExecutionService {
    /**
     * 执行单个优化动作
     * @param action 要执行的优化动作
     * @return 执行结果（true表示成功，false表示失败）
     */
    boolean executeAction(Action action);

    /**
     * 批量执行优化动作
     * @param actions 要执行的优化动作列表
     * @return 执行结果列表，与输入列表一一对应
     */
    boolean[] executeBatchActions(Action[] actions);

    /**
     * 调整负载均衡权重
     * @param serviceName 目标服务名称
     * @param weights 新的权重分配（key为实例ID，value为权重值）
     * @return 执行结果
     */
    boolean adjustLoadBalanceWeights(String serviceName, java.util.Map<String, Double> weights);

    /**
     * 修改熔断阈值
     * @param serviceName 目标服务名称
     * @param resourceName 目标资源名称
     * @param newThresholds 新的熔断阈值配置
     * @return 执行结果
     */
    boolean modifyCircuitBreakerThresholds(String serviceName, String resourceName, java.util.Map<String, Object> newThresholds);

    /**
     * 变更事务隔离级别
     * @param serviceName 目标服务名称
     * @param newIsolationLevel 新的事务隔离级别
     * @return 执行结果
     */
    boolean changeTransactionIsolationLevel(String serviceName, String newIsolationLevel);

    /**
     * 弹性伸缩服务实例
     * @param serviceName 目标服务名称
     * @param instanceCount 目标实例数量
     * @return 执行结果
     */
    boolean scaleServiceInstances(String serviceName, int instanceCount);

    /**
     * 恢复故障服务
     * @param serviceName 目标服务名称
     * @param instanceId 故障实例ID（可选，为空则恢复所有实例）
     * @return 执行结果
     */
    boolean recoverFailedService(String serviceName, String instanceId);

    /**
     * 优化事务超时时间
     * @param serviceName 目标服务名称
     * @param newTimeout 新的事务超时时间（毫秒）
     * @return 执行结果
     */
    boolean optimizeTransactionTimeout(String serviceName, long newTimeout);

    /**
     * 调整流量路由
     * @param serviceName 目标服务名称
     * @param routingRules 新的路由规则
     * @return 执行结果
     */
    boolean routeTraffic(String serviceName, java.util.Map<String, Object> routingRules);
}