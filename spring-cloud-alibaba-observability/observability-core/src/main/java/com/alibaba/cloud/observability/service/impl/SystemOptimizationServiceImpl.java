package com.alibaba.cloud.observability.service.impl;

import com.alibaba.cloud.observability.model.Action;
import com.alibaba.cloud.observability.model.SystemState;
import com.alibaba.cloud.observability.model.Action.ActionType;
import com.alibaba.cloud.observability.service.DataCollectionService;
import com.alibaba.cloud.observability.service.ReinforcementLearningService;
import com.alibaba.cloud.observability.service.ActionExecutionService;
import com.alibaba.cloud.observability.service.FaultDetectionService;
import com.alibaba.cloud.observability.service.SystemOptimizationService;
import com.alibaba.cloud.observability.model.ServiceTopology;
import com.alibaba.cloud.observability.model.TrafficMetrics;
import com.alibaba.cloud.observability.model.TransactionChain;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * 系统优化服务实现类
 * 负责协调数据收集、强化学习决策和动作执行，实现端到端的自动化优化
 */
@Service
public class SystemOptimizationServiceImpl implements SystemOptimizationService {
    private static final Logger logger = LoggerFactory.getLogger(SystemOptimizationServiceImpl.class);

    private final DataCollectionService dataCollectionService;
    private final ReinforcementLearningService reinforcementLearningService;
    private final ActionExecutionService actionExecutionService;
    private final FaultDetectionService faultDetectionService;
    private final TaskScheduler taskScheduler;

    /**
     * 构造函数注入所有依赖项
     */
    public SystemOptimizationServiceImpl(
            DataCollectionService dataCollectionService,
            ReinforcementLearningService reinforcementLearningService,
            ActionExecutionService actionExecutionService,
            FaultDetectionService faultDetectionService,
            TaskScheduler taskScheduler) {
        this.dataCollectionService = dataCollectionService;
        this.reinforcementLearningService = reinforcementLearningService;
        this.actionExecutionService = actionExecutionService;
        this.faultDetectionService = faultDetectionService;
        this.taskScheduler = taskScheduler;
    }

    @Value("${optimization.loop.interval:30000}")
    private long optimizationLoopInterval;

    @Value("${optimization.emergency.threshold:0.3}")
    private double emergencyThreshold;

    @Value("${optimization.max.actions.per.loop:3}")
    private int maxActionsPerLoop;

    // 优化历史记录
    private List<OptimizationHistory> optimizationHistory;

    // 最近的系统状态
    private SystemState lastSystemState;

    // 优化循环任务
    private ScheduledFuture<?> optimizationLoopTask;

    // 系统是否正在优化
    private volatile boolean isOptimizing;

    // 紧急恢复任务
    private ScheduledFuture<?> emergencyRecoveryTask;

    @PostConstruct
    public void init() {
        try {
            // 初始化优化历史
            optimizationHistory = new CopyOnWriteArrayList<>();

            // 初始化系统状态
            lastSystemState = dataCollectionService.getSystemState();

            // 初始化优化状态
            isOptimizing = false;

            logger.info("SystemOptimizationServiceImpl initialized successfully");
        } catch (Exception e) {
            logger.error("Failed to initialize SystemOptimizationServiceImpl", e);
            throw new RuntimeException("Failed to initialize SystemOptimizationServiceImpl", e);
        }
    }

    @PreDestroy
    public void destroy() {
        try {
            // 停止优化循环
            if (optimizationLoopTask != null && !optimizationLoopTask.isCancelled()) {
                optimizationLoopTask.cancel(true);
            }

            // 停止紧急恢复任务
            if (emergencyRecoveryTask != null && !emergencyRecoveryTask.isCancelled()) {
                emergencyRecoveryTask.cancel(true);
            }

            logger.info("SystemOptimizationServiceImpl destroyed successfully");
        } catch (Exception e) {
            logger.error("Failed to destroy SystemOptimizationServiceImpl", e);
        }
    }

    @Override
    public void executeOptimizationLoop() {
        if (isOptimizing) {
            logger.info("Optimization loop is already running");
            return;
        }

        try {
            isOptimizing = true;
            logger.info("Starting optimization loop");

            // 1. 收集当前系统状态
            SystemState currentState = dataCollectionService.getSystemState();
            if (currentState == null) {
                logger.warn("Failed to collect system state, skipping optimization loop");
                return;
            }

            // 2. 检测故障
            Map<String, List<String>> faults = faultDetectionService.detectFaults(currentState);
            if (!faults.isEmpty()) {
                logger.warn("Detected faults: {}, initiating emergency recovery", faults);
                emergencyRecovery(faults);
            }

            // 3. 预测最佳优化动作
            List<Action> recommendedActions = reinforcementLearningService.predictBatchActions(currentState, maxActionsPerLoop);
            if (recommendedActions == null || recommendedActions.isEmpty()) {
                logger.info("No recommended actions from reinforcement learning model");
                return;
            }

            // 4. 执行优化动作
            List<Boolean> executionResults = actionExecutionService.executeBatchActions(recommendedActions);

            // 5. 等待一段时间让系统达到稳定状态
            Thread.sleep(5000);

            // 6. 收集执行后的系统状态
            SystemState newState = dataCollectionService.getSystemState();
            if (newState == null) {
                logger.warn("Failed to collect system state after action execution, skipping reward calculation");
                return;
            }

            // 7. 评估动作效果
            List<Double> rewards = new ArrayList<>();
            for (int i = 0; i < recommendedActions.size(); i++) {
                Action action = recommendedActions.get(i);
                boolean success = executionResults.get(i);
                double reward = 0.0;

                if (success) {
                    reward = reinforcementLearningService.evaluateActionEffect(lastSystemState, newState, action);
                } else {
                    reward = -5.0; // 动作执行失败给予惩罚
                }

                rewards.add(reward);
                logger.info("Action evaluation: {} on {} - Success: {}, Reward: {}", 
                    action.getType(), action.getTargetService(), success, reward);
            }

            // 8. 训练强化学习模型
            if (lastSystemState != null) {
                reinforcementLearningService.trainModel(
                    Arrays.asList(lastSystemState, newState),
                    recommendedActions,
                    rewards
                );
            }

            // 9. 记录优化历史
            OptimizationHistory history = new OptimizationHistory(
                Instant.now(),
                currentState,
                recommendedActions,
                executionResults,
                rewards,
                faults
            );
            optimizationHistory.add(history);

            // 10. 更新最后系统状态
            lastSystemState = newState;

            logger.info("Optimization loop completed successfully");
        } catch (Exception e) {
            logger.error("Failed to execute optimization loop", e);
        } finally {
            isOptimizing = false;
        }
    }

    @Override
    public void startContinuousOptimization() {
        if (optimizationLoopTask != null && !optimizationLoopTask.isCancelled()) {
            logger.info("Continuous optimization is already running");
            return;
        }

        // 定时执行优化循环
        optimizationLoopTask = taskScheduler.scheduleAtFixedRate(
            this::executeOptimizationLoop,
            optimizationLoopInterval
        );

        logger.info("Started continuous optimization with interval: {}ms", optimizationLoopInterval);
    }

    @Override
    public void stopContinuousOptimization() {
        if (optimizationLoopTask == null || optimizationLoopTask.isCancelled()) {
            logger.info("Continuous optimization is not running");
            return;
        }

        optimizationLoopTask.cancel(true);
        optimizationLoopTask = null;

        logger.info("Stopped continuous optimization");
    }

    @Override
    public void emergencyRecovery(Map<String, List<String>> faults) {
        try {
            logger.info("Initiating emergency recovery for faults: {}", faults);

            // 1. 定位故障根源
            Map<String, List<String>> rootCauses = faultDetectionService.locateRootCauses(faults);
            logger.info("Root causes of faults: {}", rootCauses);

            // 2. 生成应急恢复动作
            List<Action> recoveryActions = generateEmergencyRecoveryActions(rootCauses);
            if (recoveryActions == null || recoveryActions.isEmpty()) {
                logger.warn("No recovery actions generated for faults");
                return;
            }

            // 3. 执行应急恢复动作
            List<Boolean> executionResults = actionExecutionService.executeBatchActions(recoveryActions);

            // 4. 验证恢复效果
            Thread.sleep(3000);
            SystemState postRecoveryState = dataCollectionService.getSystemState();
            Map<String, List<String>> remainingFaults = faultDetectionService.detectFaults(postRecoveryState);

            if (remainingFaults.isEmpty()) {
                logger.info("Emergency recovery successful, all faults resolved");
            } else {
                logger.warn("Emergency recovery partially successful, remaining faults: {}", remainingFaults);
                // 可以尝试更激进的恢复策略
                List<Action> aggressiveRecoveryActions = generateAggressiveRecoveryActions(remainingFaults);
                if (!aggressiveRecoveryActions.isEmpty()) {
                    logger.info("Trying aggressive recovery actions");
                    actionExecutionService.executeBatchActions(aggressiveRecoveryActions);
                }
            }
        } catch (Exception e) {
            logger.error("Failed to perform emergency recovery", e);
        }
    }

    @Override
    public SystemState getCurrentSystemState() {
        return dataCollectionService.getSystemState();
    }

    @Override
    public List<OptimizationHistory> getOptimizationHistory() {
        return Collections.unmodifiableList(optimizationHistory);
    }

    /**
     * 生成应急恢复动作
     */
    private List<Action> generateEmergencyRecoveryActions(Map<String, List<String>> rootCauses) {
        List<Action> recoveryActions = new ArrayList<>();

        // 针对每个根因生成恢复动作
        rootCauses.forEach((service, causes) -> {
            for (String cause : causes) {
                Action action = createRecoveryActionForCause(service, cause);
                if (action != null) {
                    recoveryActions.add(action);
                }
            }
        });

        return recoveryActions;
    }

    /**
     * 为特定故障原因生成恢复动作
     */
    private Action createRecoveryActionForCause(String service, String cause) {
        Action action = new Action();
        action.setTargetService(service);

        Map<String, Object> parameters = new HashMap<>();

        if (cause.contains("high error rate") || cause.contains("circuit breaker open")) {
            // 高错误率或熔断打开：降低熔断阈值，快速熔断
            action.setType(ActionType.MODIFY_CIRCUIT_BREAKER_THRESHOLDS);
            parameters.put("errorRateThreshold", 0.01);
            parameters.put("slowCallRateThreshold", 0.1);
            parameters.put("slowCallDurationThreshold", 500L);
        } else if (cause.contains("high latency") || cause.contains("slow response")) {
            // 高延迟：调整负载均衡权重，将流量导向更健康的实例
            action.setType(ActionType.ADJUST_LOAD_BALANCE_WEIGHTS);
            parameters.put("weights", getHealthBasedWeights(service));
        } else if (cause.contains("transaction failure") || cause.contains("data inconsistency")) {
            // 事务失败或数据不一致：提高事务隔离级别
            action.setType(ActionType.CHANGE_TRANSACTION_ISOLATION_LEVEL);
            parameters.put("newIsolationLevel", "SERIALIZABLE");
        } else if (cause.contains("high resource utilization") || cause.contains("overloaded")) {
            // 高资源利用率或过载：扩容服务实例
            action.setType(ActionType.SCALE_SERVICE_INSTANCES);
            parameters.put("instanceCount", getCurrentInstanceCount(service) + 1);
        } else {
            // 未知故障：默认动作是调整负载均衡权重
            action.setType(ActionType.ADJUST_LOAD_BALANCE_WEIGHTS);
            parameters.put("weights", getHealthBasedWeights(service));
        }

        action.setParameters(parameters);
        return action;
    }

    /**
     * 生成激进的恢复动作
     */
    private List<Action> generateAggressiveRecoveryActions(Map<String, List<String>> remainingFaults) {
        List<Action> recoveryActions = new ArrayList<>();

        // 针对剩余故障生成更激进的恢复动作
        remainingFaults.forEach((service, causes) -> {
            for (String cause : causes) {
                Action action = new Action();
                action.setTargetService(service);

                Map<String, Object> parameters = new HashMap<>();

                if (cause.contains("high error rate") || cause.contains("circuit breaker open")) {
                    // 更激进的熔断策略
                    action.setType(ActionType.MODIFY_CIRCUIT_BREAKER_THRESHOLDS);
                    parameters.put("errorRateThreshold", 0.005);
                    parameters.put("slowCallRateThreshold", 0.05);
                    parameters.put("slowCallDurationThreshold", 300L);
                } else if (cause.contains("high latency") || cause.contains("slow response")) {
                    // 流量路由到最健康的实例
                    action.setType(ActionType.ROUTE_TRAFFIC);
                    parameters.put("routingRules", getHealthBasedRoutingRules(service));
                } else if (cause.contains("high resource utilization") || cause.contains("overloaded")) {
                    // 更激进的扩容
                    action.setType(ActionType.SCALE_SERVICE_INSTANCES);
                    parameters.put("instanceCount", getCurrentInstanceCount(service) + 2);
                }

                action.setParameters(parameters);
                recoveryActions.add(action);
            }
        });

        return recoveryActions;
    }

    /**
     * 获取基于健康状况的负载均衡权重
     */
    private Map<String, Double> getHealthBasedWeights(String service) {
        SystemState currentState = dataCollectionService.getSystemState();
        if (currentState == null || currentState.getServiceHealthScores() == null) {
            return Collections.emptyMap();
        }

        Map<String, Double> healthScores = currentState.getServiceHealthScores();
        return healthScores.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(service))
                .collect(Collectors.toMap(
                    Map.Entry::getKey,
                    entry -> Math.max(0.1, entry.getValue()) // 权重不低于0.1
                ));
    }

    /**
     * 获取基于健康状况的路由规则
     */
    private Map<String, Object> getHealthBasedRoutingRules(String service) {
        SystemState currentState = dataCollectionService.getSystemState();
        if (currentState == null || currentState.getServiceHealthScores() == null) {
            return Collections.emptyMap();
        }

        Map<String, Double> healthScores = currentState.getServiceHealthScores();
        List<Map.Entry<String, Double>> sortedServices = healthScores.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(service))
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .collect(Collectors.toList());

        Map<String, Object> routingRules = new HashMap<>();
        if (!sortedServices.isEmpty()) {
            // 最健康的服务接收100%的流量
            String healthiestService = sortedServices.get(0).getKey();
            routingRules.put(healthiestService, 1.0);
        }

        return routingRules;
    }

    /**
     * 获取当前服务实例数量
     */
    private int getCurrentInstanceCount(String service) {
        SystemState currentState = dataCollectionService.getSystemState();
        if (currentState == null || currentState.getServiceTopology() == null || 
            currentState.getServiceTopology().getServiceWeights() == null) {
            return 1; // 默认1个实例
        }

        return currentState.getServiceTopology().getServiceWeights().size();
    }

    /**
     * 优化历史记录类
     */
    public static class OptimizationHistory {
        private Instant timestamp;
        private SystemState initialState;
        private List<Action> actions;
        private List<Boolean> executionResults;
        private List<Double> rewards;
        private Map<String, List<String>> detectedFaults;

        public OptimizationHistory(Instant timestamp, SystemState initialState, List<Action> actions, 
                                   List<Boolean> executionResults, List<Double> rewards, 
                                   Map<String, List<String>> detectedFaults) {
            this.timestamp = timestamp;
            this.initialState = initialState;
            this.actions = actions;
            this.executionResults = executionResults;
            this.rewards = rewards;
            this.detectedFaults = detectedFaults;
        }

        // Getter methods
        public Instant getTimestamp() { return timestamp; }
        public SystemState getInitialState() { return initialState; }
        public List<Action> getActions() { return actions; }
        public List<Boolean> getExecutionResults() { return executionResults; }
        public List<Double> getRewards() { return rewards; }
        public Map<String, List<String>> getDetectedFaults() { return detectedFaults; }
    }
}