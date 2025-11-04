package com.alibaba.cloud.observability.service;

import com.alibaba.cloud.observability.model.TransactionChain;

import java.util.List;
import java.util.Map;

/**
 * 故障检测服务接口
 * 负责实时监测系统故障并进行智能定位
 */
public interface FaultDetectionService {
    /**
     * 检测系统中的故障
     * @return 故障检测结果，key为服务名称，value为故障类型和详细信息
     */
    Map<String, Map<String, Object>> detectFaults();

    /**
     * 定位故障根源
     * @param faultyServices 疑似故障服务列表
     * @param transactionChains 相关事务链路数据
     * @return 故障根源分析结果
     */
    Map<String, Object> locateRootCause(List<String> faultyServices, List<TransactionChain> transactionChains);

    /**
     * 预测潜在故障
     * @param timeWindow 预测时间窗口（毫秒）
     * @return 潜在故障预测结果
     */
    Map<String, Double> predictPotentialFaults(long timeWindow);

    /**
     * 获取服务依赖关系图
     * @return 服务依赖关系图（邻接列表表示）
     */
    Map<String, List<String>> getServiceDependencyGraph();

    /**
     * 监测服务健康状态
     * @param serviceName 服务名称（可选，为空则监测所有服务）
     * @return 服务健康状态
     */
    Map<String, Object> monitorServiceHealth(String serviceName);

    /**
     * 设置故障检测阈值
     * @param thresholds 故障检测阈值配置
     */
    void setDetectionThresholds(Map<String, Object> thresholds);

    /**
     * 获取当前故障检测阈值
     * @return 当前故障检测阈值配置
     */
    Map<String, Object> getDetectionThresholds();
}