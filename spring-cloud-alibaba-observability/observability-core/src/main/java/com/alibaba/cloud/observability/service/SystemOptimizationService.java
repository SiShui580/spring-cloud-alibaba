package com.alibaba.cloud.observability.service;

import com.alibaba.cloud.observability.model.Action;
import com.alibaba.cloud.observability.model.SystemState;

import java.util.List;
import java.util.Map;

/**
 * 系统优化服务接口
 * 协调数据收集、强化学习决策和动作执行，实现全链路AI自适应调度与跨组件故障自愈
 */
public interface SystemOptimizationService {
    /**
     * 执行一次完整的系统优化循环
     * @return 优化结果，包括执行的动作和效果评估
     */
    Map<String, Object> executeOptimizationCycle();

    /**
     * 启动持续优化模式
     * @param interval 优化间隔（毫秒）
     */
    void startContinuousOptimization(long interval);

    /**
     * 停止持续优化模式
     */
    void stopContinuousOptimization();

    /**
     * 执行应急故障恢复
     * @param faultInfo 故障信息
     * @return 故障恢复结果
     */
    Map<String, Object> executeEmergencyRecovery(Map<String, Object> faultInfo);

    /**
     * 获取当前系统状态
     * @return 当前系统状态
     */
    SystemState getCurrentSystemState();

    /**
     * 获取优化历史记录
     * @param limit 记录数量限制
     * @return 优化历史记录
     */
    List<Map<String, Object>> getOptimizationHistory(int limit);

    /**
     * 设置优化目标
     * @param objectives 优化目标配置
     */
    void setOptimizationObjectives(Map<String, Object> objectives);

    /**
     * 获取当前优化目标
     * @return 当前优化目标配置
     */
    Map<String, Object> getOptimizationObjectives();

    /**
     * 启用/禁用特定优化功能
     * @param featureName 功能名称
     * @param enabled 是否启用
     */
    void toggleOptimizationFeature(String featureName, boolean enabled);

    /**
     * 获取系统优化建议
     * @return 系统优化建议
     */
    List<Map<String, Object>> getOptimizationSuggestions();
}