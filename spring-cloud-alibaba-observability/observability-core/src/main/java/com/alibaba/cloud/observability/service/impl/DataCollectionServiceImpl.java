package com.alibaba.cloud.observability.service.impl;

import com.alibaba.cloud.observability.model.ServiceTopology;
import com.alibaba.cloud.observability.model.TrafficMetrics;
import com.alibaba.cloud.observability.model.TransactionChain;
import com.alibaba.cloud.observability.service.DataCollectionService;
import com.alibaba.csp.sentinel.cluster.ClusterStateManager;
import com.alibaba.csp.sentinel.init.InitExecutor;
import com.alibaba.csp.sentinel.metric.MetricSearcher;
import com.alibaba.csp.sentinel.metric.extension.MetricExtension;
import com.alibaba.csp.sentinel.node.ClusterNode;
import com.alibaba.csp.sentinel.node.DefaultNode;
import com.alibaba.csp.sentinel.node.IntervalProperty;
import com.alibaba.csp.sentinel.node.Node;
import com.alibaba.csp.sentinel.slotchain.ResourceWrapper;
import com.alibaba.nacos.api.NacosFactory;
import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.ListView;
import io.seata.core.context.RootContext;
import io.seata.core.exception.TransactionException;
import io.seata.tm.api.GlobalTransaction;
import io.seata.tm.api.GlobalTransactionContext;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.serviceregistry.Registration;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 数据收集服务实现类
 * 负责从Nacos、Sentinel、Seata等组件收集系统状态数据
 */
@Service
public class DataCollectionServiceImpl implements DataCollectionService {
    private static final Logger logger = LoggerFactory.getLogger(DataCollectionServiceImpl.class);

    @Autowired
    private DiscoveryClient discoveryClient;

    @Autowired(required = false)
    private Registration registration;

    @Value("${spring.cloud.nacos.discovery.server-addr:localhost:8848}")
    private String nacosServerAddr;

    @Value("${spring.cloud.nacos.discovery.namespace:}")
    private String nacosNamespace;

    @Value("${spring.application.name:}")
    private String serviceName;

    private NamingService namingService;
    private ScheduledExecutorService executorService;
    private Map<String, ServiceTopology> serviceTopologyCache;
    private Map<String, TrafficMetrics> trafficMetricsCache;
    private Map<String, List<TransactionChain>> transactionHistory;

    @PostConstruct
    public void init() {
        try {
            // 初始化Nacos命名服务
            Properties properties = new Properties();
            properties.put("serverAddr", nacosServerAddr);
            if (StringUtils.isNotBlank(nacosNamespace)) {
                properties.put("namespace", nacosNamespace);
            }
            namingService = NacosFactory.createNamingService(properties);

            // 初始化Sentinel
            InitExecutor.doInit();

            // 初始化缓存
            serviceTopologyCache = new ConcurrentHashMap<>();
            trafficMetricsCache = new ConcurrentHashMap<>();
            transactionHistory = new ConcurrentHashMap<>();

            // 初始化定时任务
            executorService = Executors.newSingleThreadScheduledExecutor();
            executorService.scheduleAtFixedRate(this::refreshDataCollectors, 0, 30, TimeUnit.SECONDS);

            logger.info("DataCollectionServiceImpl initialized successfully");
        } catch (Exception e) {
            logger.error("Failed to initialize DataCollectionServiceImpl", e);
            throw new RuntimeException("Failed to initialize DataCollectionServiceImpl", e);
        }
    }

    @PreDestroy
    public void destroy() {
        if (executorService != null) {
            executorService.shutdown();
        }
        if (namingService != null) {
            try {
                namingService.shutDown();
            } catch (NacosException e) {
                logger.error("Failed to shut down NamingService", e);
            }
        }
        logger.info("DataCollectionServiceImpl destroyed");
    }

    @Override
    public ServiceTopology collectServiceTopology() {
        if (serviceTopologyCache.containsKey(serviceName)) {
            return serviceTopologyCache.get(serviceName);
        }

        ServiceTopology topology = new ServiceTopology();
        topology.setServiceName(serviceName);
        topology.setServiceId(registration != null ? registration.getServiceId() : serviceName);

        try {
            // 获取所有服务名称
            ListView<String> services = namingService.getServicesOfServer(1, Integer.MAX_VALUE);
            List<String> serviceNames = services.getData();

            // 构建服务依赖关系
            Map<String, List<String>> dependencies = new HashMap<>();
            for (String name : serviceNames) {
                List<Instance> instances = namingService.selectInstances(name, true);
                if (!instances.isEmpty()) {
                    // 简化处理：假设所有服务之间都有潜在依赖
                    // 实际应用中应根据调用链数据构建依赖关系
                    dependencies.put(name, serviceNames.stream()
                            .filter(n -> !n.equals(name))
                            .collect(Collectors.toList()));
                }
            }
            topology.setDependencies(dependencies.getOrDefault(serviceName, Collections.emptyList()));

            // 构建调用链（简化处理）
            Map<String, List<String>> callChains = new HashMap<>();
            callChains.put("default", Arrays.asList(serviceName));
            topology.setCallChains(callChains);

            // 初始化服务权重
            Map<String, Double> serviceWeights = new HashMap<>();
            serviceNames.forEach(name -> serviceWeights.put(name, 1.0));
            topology.setServiceWeights(serviceWeights);

            topology.setLastUpdatedTime(System.currentTimeMillis());
            serviceTopologyCache.put(serviceName, topology);

            logger.debug("Collected service topology for {}", serviceName);
        } catch (NacosException e) {
            logger.error("Failed to collect service topology from Nacos", e);
        }

        return topology;
    }

    @Override
    public TrafficMetrics collectTrafficMetrics(String serviceName) {
        if (trafficMetricsCache.containsKey(serviceName)) {
            return trafficMetricsCache.get(serviceName);
        }

        TrafficMetrics metrics = new TrafficMetrics();
        metrics.setServiceName(serviceName);
        metrics.setResourceName("all");
        metrics.setTimestamp(System.currentTimeMillis());

        try {
            // 获取Sentinel的全局统计数据
            MetricExtension metricExtension = MetricSearcher.getMetricExtension();
            if (metricExtension != null) {
                long[] globalStats = metricExtension.getGlobalSnapshot();
                if (globalStats != null && globalStats.length >= 7) {
                    metrics.setRequestCount(globalStats[0]);
                    metrics.setSuccessCount(globalStats[1]);
                    metrics.setFailureCount(globalStats[2]);
                    metrics.setRt(globalStats[3]);
                    metrics.setBlockedCount(globalStats[4]);
                    metrics.setQps(globalStats[5]);
                    metrics.setTps(globalStats[6]);
                }
            }

            // 获取每个资源的详细统计数据
            Map<String, Node> clusterNodes = ClusterStateManager.getClusterNodes();
            if (clusterNodes != null && !clusterNodes.isEmpty()) {
                Map<String, Object> extendedMetrics = new HashMap<>();
                clusterNodes.forEach((resource, node) -> {
                    Map<String, Object> resourceStats = new HashMap<>();
                    resourceStats.put("requestCount", node.totalRequest());
                    resourceStats.put("successCount", node.success());
                    resourceStats.put("failureCount", node.exception());
                    resourceStats.put("rt", node.avgRt());
                    resourceStats.put("blockedCount", node.blocked());
                    resourceStats.put("qps", node.qps());
                    extendedMetrics.put(resource, resourceStats);
                });
                metrics.setExtendedMetrics(extendedMetrics);
            }

            trafficMetricsCache.put(serviceName, metrics);
            logger.debug("Collected traffic metrics for {}", serviceName);
        } catch (Exception e) {
            logger.error("Failed to collect traffic metrics from Sentinel", e);
        }

        return metrics;
    }

    @Override
    public Map<String, TransactionChain> collectRecentTransactions(long timeWindow) {
        Map<String, TransactionChain> recentTransactions = new HashMap<>();
        long cutoffTime = System.currentTimeMillis() - timeWindow;

        // 从事务历史中筛选最近的事务
        transactionHistory.forEach((service, transactions) -> {
            transactions.stream()
                    .filter(tx -> tx.getStartTime() >= cutoffTime)
                    .forEach(tx -> recentTransactions.put(tx.getTransactionId(), tx));
        });

        return recentTransactions;
    }

    @Override
    public Map<String, Double> calculateServiceHealthScores() {
        Map<String, Double> healthScores = new HashMap<>();
        List<String> services = discoveryClient.getServices();

        for (String service : services) {
            double healthScore = 1.0;
            TrafficMetrics metrics = collectTrafficMetrics(service);

            if (metrics != null) {
                long totalRequests = metrics.getRequestCount();
                if (totalRequests > 0) {
                    // 成功率占60%
                    double successRate = (double) metrics.getSuccessCount() / totalRequests;
                    healthScore *= (successRate * 0.6 + 0.4);

                    // 响应时间占20%
                    long avgRt = metrics.getRt();
                    if (avgRt > 1000) { // 超过1秒响应时间开始扣分
                        healthScore *= (1.0 - Math.min((avgRt - 1000) / 10000.0, 0.2));
                    }

                    // 错误率占20%
                    double errorRate = (double) metrics.getFailureCount() / totalRequests;
                    healthScore *= (1.0 - Math.min(errorRate, 0.2));
                }
            }

            // 确保健康得分在0.1到1.0之间
            healthScore = Math.max(0.1, Math.min(healthScore, 1.0));
            healthScores.put(service, healthScore);
        }

        return healthScores;
    }

    @Override
    public Map<String, Integer> collectActiveConnections() {
        Map<String, Integer> activeConnections = new HashMap<>();
        List<String> services = discoveryClient.getServices();

        // 简化处理：使用线程数作为活跃连接数的近似值
        ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
        int threadCount = threadMXBean.getThreadCount();

        services.forEach(service -> activeConnections.put(service, threadCount));
        return activeConnections;
    }

    @Override
    public Map<String, Long> collectQueueLengths() {
        Map<String, Long> queueLengths = new HashMap<>();
        List<String> services = discoveryClient.getServices();

        // 简化处理：使用等待线程数作为队列长度的近似值
        ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
        long waitingThreadCount = threadMXBean.getThreadInfo(threadMXBean.getAllThreadIds())
                .stream()
                .filter(threadInfo -> threadInfo != null && threadInfo.getThreadState() == Thread.State.WAITING)
                .count();

        services.forEach(service -> queueLengths.put(service, waitingThreadCount));
        return queueLengths;
    }

    @Override
    public void refreshDataCollectors() {
        try {
            // 刷新服务拓扑
            collectServiceTopology();

            // 刷新流量指标
            collectTrafficMetrics(serviceName);

            // 收集当前事务信息
            collectCurrentTransaction();

            logger.debug("Data collectors refreshed");
        } catch (Exception e) {
            logger.error("Failed to refresh data collectors", e);
        }
    }

    /**
     * 收集当前事务信息
     */
    private void collectCurrentTransaction() {
        try {
            if (RootContext.getXID() != null) {
                GlobalTransaction tx = GlobalTransactionContext.getCurrentOrCreate();
                TransactionChain transactionChain = new TransactionChain();
                transactionChain.setTransactionId(tx.getXid());
                transactionChain.setServiceName(serviceName);
                transactionChain.setStartTime(System.currentTimeMillis());
                transactionChain.setStatus(TransactionChain.TransactionStatus.STARTED);
                transactionChain.setIsolationLevel(tx.getTransactionInfo().getTransactionIsolationLevel().name());

                // 简化处理：假设只有当前服务参与事务
                transactionChain.setParticipants(Collections.singletonList(serviceName));

                transactionHistory.computeIfAbsent(serviceName, k -> new ArrayList<>())
                        .add(transactionChain);

                // 清理旧的事务历史（保留最近1小时）
                cleanupOldTransactions();
            }
        } catch (TransactionException e) {
            logger.error("Failed to collect current transaction", e);
        }
    }

    /**
     * 清理旧的事务历史
     */
    private void cleanupOldTransactions() {
        long cutoffTime = System.currentTimeMillis() - 3600000; // 1小时
        transactionHistory.forEach((service, transactions) -> {
            transactions.removeIf(tx -> tx.getStartTime() < cutoffTime);
        });
    }
}