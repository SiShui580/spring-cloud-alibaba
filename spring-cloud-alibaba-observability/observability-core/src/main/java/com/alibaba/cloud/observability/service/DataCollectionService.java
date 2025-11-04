package com.alibaba.cloud.observability.service;

import com.alibaba.cloud.observability.model.ServiceTopology;
import com.alibaba.cloud.observability.model.TrafficMetrics;
import com.alibaba.cloud.observability.model.TransactionChain;

import java.util.Map;

/**
 * 数据收集服务接口
 * 负责从Nacos、Sentinel、Seata等组件收集系统状态数据
 */
public interface DataCollectionService {
    /**
     * 从Nacos收集服务拓扑信息
     * @return 服务拓扑模型
     */
    ServiceTopology collectServiceTopology();

    /**
     * 从Sentinel收集实时流量指标
     * @param serviceName 服务名称（可选，为空则收集所有服务）
     * @return 流量指标模型
     */
    TrafficMetrics collectTrafficMetrics(String serviceName);

    /**
     * 从Seata收集最近的事务链路数据
     * @param timeWindow 时间窗口（毫秒）
     * @return 事务链路映射，key为事务ID
     */
    Map<String, TransactionChain> collectRecentTransactions(long timeWindow);

    /**
     * 计算服务健康得分
     * @return 服务健康得分映射，key为服务名称，value为0-1之间的得分
     */
    Map<String, Double> calculateServiceHealthScores();

    /**
     * 收集系统的活跃连接数
     * @return 活跃连接数映射，key为服务名称
     */
    Map<String, Integer> collectActiveConnections();

    /**
     * 收集系统的队列长度
     * @return 队列长度映射，key为服务名称
     */
    Map<String, Long> collectQueueLengths();

    /**
     * 刷新所有数据收集器
     */
    void refreshDataCollectors();
}