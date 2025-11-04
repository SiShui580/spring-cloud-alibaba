package com.alibaba.cloud.observability.service.impl;

import com.alibaba.cloud.observability.model.Action;
import com.alibaba.cloud.observability.model.Action.ActionType;
import com.alibaba.cloud.observability.model.SystemState;
import com.alibaba.cloud.observability.service.ReinforcementLearningService;
import org.deeplearning4j.nn.conf.ComputationGraphConfiguration;
import org.deeplearning4j.nn.conf.NeuralNetConfiguration;
import org.deeplearning4j.nn.conf.layers.DenseLayer;
import org.deeplearning4j.nn.conf.layers.OutputLayer;
import org.deeplearning4j.nn.graph.ComputationGraph;
import org.deeplearning4j.nn.weights.WeightInit;
import org.deeplearning4j.rl4j.learning.sync.qlearning.discrete.QLearningDiscreteDense;
import org.deeplearning4j.rl4j.learning.sync.qlearning.discrete.QLearningDiscreteDenseDQL;
import org.deeplearning4j.rl4j.network.dqn.DQNFactoryStdDense;
import org.deeplearning4j.rl4j.network.dqn.IDQN;
import org.deeplearning4j.rl4j.space.DiscreteSpace;
import org.deeplearning4j.rl4j.space.ObservationSpace;
import org.deeplearning4j.rl4j.space.ArrayObservationSpace;
import org.nd4j.linalg.activations.Activation;
import org.nd4j.linalg.api.ndarray.INDArray;
import org.nd4j.linalg.factory.Nd4j;
import org.nd4j.linalg.lossfunctions.LossFunctions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 强化学习服务实现类
 * 负责训练模型、预测优化动作并评估动作效果
 * 使用Deep Q-Learning算法和DeepLearning4j库
 */
@Service
public class ReinforcementLearningServiceImpl implements ReinforcementLearningService {
    private static final Logger logger = LoggerFactory.getLogger(ReinforcementLearningServiceImpl.class);

    // 状态空间维度
    private static final int STATE_SPACE_SIZE = 10;
    // 动作空间大小
    private static final int ACTION_SPACE_SIZE = ActionType.values().length;
    // 折扣因子
    private static final double GAMMA = 0.9;
    // 学习率
    private static final double LEARNING_RATE = 0.001;
    // 探索率
    private static final double EPSILON = 0.1;
    // 目标网络更新频率
    private static final int TARGET_UPDATE_FREQUENCY = 100;

    @Value("${rl.model.path:}")
    private String modelPath;

    @Value("${rl.training.enabled:true}")
    private boolean trainingEnabled;

    // 强化学习模型
    private ComputationGraph model;
    // 目标网络
    private ComputationGraph targetModel;
    // 状态历史
    private List<SystemState> stateHistory;
    // 动作历史
    private List<Action> actionHistory;
    // 奖励历史
    private List<Double> rewardHistory;
    // 训练步数计数器
    private int trainingSteps;

    @PostConstruct
    public void init() {
        try {
            // 初始化模型
            initializeModel();

            // 初始化历史记录
            stateHistory = new ArrayList<>();
            actionHistory = new ArrayList<>();
            rewardHistory = new ArrayList<>();
            trainingSteps = 0;

            logger.info("ReinforcementLearningServiceImpl initialized successfully");
        } catch (Exception e) {
            logger.error("Failed to initialize ReinforcementLearningServiceImpl", e);
            throw new RuntimeException("Failed to initialize ReinforcementLearningServiceImpl", e);
        }
    }

    @Override
    public void initializeModel() {
        try {
            // 如果指定了模型路径，尝试加载预训练模型
            if (modelPath != null && !modelPath.isEmpty()) {
                loadPretrainedModel(modelPath);
                logger.info("Loaded pretrained model from {}", modelPath);
                return;
            }

            // 否则创建新模型
            ComputationGraphConfiguration conf = new NeuralNetConfiguration.Builder()
                    .seed(123)
                    .weightInit(WeightInit.XAVIER)
                    .updater(new org.deeplearning4j.nn.conf.Updater.Builder(org.nd4j.linalg.learning.config.Adam.builder().learningRate(LEARNING_RATE).build()).build())
                    .graphBuilder()
                    .addInputs("input")
                    .addLayer("hidden1", new DenseLayer.Builder().nIn(STATE_SPACE_SIZE).nOut(64).activation(Activation.RELU).build(), "input")
                    .addLayer("hidden2", new DenseLayer.Builder().nIn(64).nOut(32).activation(Activation.RELU).build(), "hidden1")
                    .addLayer("output", new OutputLayer.Builder(LossFunctions.LossFunction.MSE).nIn(32).nOut(ACTION_SPACE_SIZE).activation(Activation.SOFTMAX).build(), "hidden2")
                    .setOutputs("output")
                    .build();

            model = new ComputationGraph(conf);
            model.init();
            targetModel = model.clone();
            targetModel.init();

            logger.info("Created new reinforcement learning model");
        } catch (Exception e) {
            logger.error("Failed to initialize reinforcement learning model", e);
            throw new RuntimeException("Failed to initialize reinforcement learning model", e);
        }
    }

    @Override
    public Action predictBestAction(SystemState currentState) {
        if (model == null) {
            logger.warn("Reinforcement learning model not initialized, returning default action");
            return createDefaultAction(currentState);
        }

        try {
            // 有一定概率进行探索
            if (Math.random() < EPSILON && trainingEnabled) {
                return selectRandomAction(currentState);
            }

            // 否则使用模型预测最佳动作
            INDArray stateArray = convertStateToINDArray(currentState);
            INDArray output = model.output(stateArray)[0];

            // 找到Q值最大的动作
            int bestActionIndex = Nd4j.argMax(output, 1).getInt(0);
            ActionType bestActionType = ActionType.values()[bestActionIndex];

            // 创建动作对象
            Action action = new Action();
            action.setType(bestActionType);
            action.setTargetService(currentState.getServiceTopology().getServiceName());
            action.setParameters(generateActionParameters(bestActionType, currentState));

            logger.debug("Predicted best action: {} for service: {}", bestActionType, action.getTargetService());
            return action;
        } catch (Exception e) {
            logger.error("Failed to predict best action", e);
            return createDefaultAction(currentState);
        }
    }

    @Override
    public List<Action> predictBatchActions(SystemState currentState, int numberOfActions) {
        List<Action> actions = new ArrayList<>();
        for (int i = 0; i < numberOfActions; i++) {
            actions.add(predictBestAction(currentState));
        }
        return actions;
    }

    @Override
    public void trainModel(List<SystemState> stateHistory, List<Action> actionHistory, List<Double> rewardHistory) {
        if (!trainingEnabled || stateHistory.size() < 2) {
            return;
        }

        try {
            // 确保有足够的样本进行训练
            if (stateHistory.size() != actionHistory.size() || actionHistory.size() != rewardHistory.size()) {
                logger.warn("Training data size mismatch, skipping training");
                return;
            }

            // 准备训练数据
            List<INDArray> inputs = new ArrayList<>();
            List<INDArray> labels = new ArrayList<>();

            for (int i = 0; i < stateHistory.size() - 1; i++) {
                SystemState currentState = stateHistory.get(i);
                SystemState nextState = stateHistory.get(i + 1);
                Action action = actionHistory.get(i);
                double reward = rewardHistory.get(i);

                INDArray currentStateArray = convertStateToINDArray(currentState);
                INDArray nextStateArray = convertStateToINDArray(nextState);

                // 使用目标网络预测下一个状态的Q值
                INDArray nextQValues = targetModel.output(nextStateArray)[0];
                double maxNextQ = Nd4j.max(nextQValues, 1).getDouble(0);

                // 计算目标Q值
                INDArray targetQValues = model.output(currentStateArray)[0].dup();
                int actionIndex = action.getType().ordinal();
                targetQValues.putScalar(0, actionIndex, reward + GAMMA * maxNextQ);

                inputs.add(currentStateArray);
                labels.add(targetQValues);
            }

            // 将输入和标签转换为INDArray
            INDArray inputArray = Nd4j.vstack(inputs);
            INDArray labelArray = Nd4j.vstack(labels);

            // 训练模型
            model.fit(inputArray, labelArray);
            trainingSteps++;

            // 定期更新目标网络
            if (trainingSteps % TARGET_UPDATE_FREQUENCY == 0) {
                targetModel = model.clone();
                logger.debug("Updated target network at step: {}", trainingSteps);
            }

            logger.debug("Model trained with {} samples, total steps: {}", stateHistory.size() - 1, trainingSteps);
        } catch (Exception e) {
            logger.error("Failed to train reinforcement learning model", e);
        }
    }

    @Override
    public double evaluateActionEffect(SystemState previousState, SystemState currentState, Action action) {
        if (previousState == null || currentState == null || action == null) {
            return 0.0;
        }

        double reward = 0.0;

        try {
            // 计算健康得分变化
            double previousHealthScore = calculateOverallHealthScore(previousState);
            double currentHealthScore = calculateOverallHealthScore(currentState);
            double healthScoreChange = currentHealthScore - previousHealthScore;
            reward += healthScoreChange * 10.0; // 健康得分变化权重为10

            // 计算性能变化
            double previousPerformance = calculatePerformanceScore(previousState);
            double currentPerformance = calculatePerformanceScore(currentState);
            double performanceChange = currentPerformance - previousPerformance;
            reward += performanceChange * 5.0; // 性能变化权重为5

            // 计算错误率变化
            double previousErrorRate = calculateErrorRate(previousState);
            double currentErrorRate = calculateErrorRate(currentState);
            double errorRateChange = previousErrorRate - currentErrorRate; // 错误率降低会带来正奖励
            reward += errorRateChange * 8.0; // 错误率变化权重为8

            // 确保奖励在合理范围内
            reward = Math.min(10.0, Math.max(-10.0, reward));

            logger.debug("Action evaluation: type={}, target={}, reward={}", 
                action.getType(), action.getTargetService(), reward);
        } catch (Exception e) {
            logger.error("Failed to evaluate action effect", e);
        }

        return reward;
    }

    @Override
    public void loadPretrainedModel(String modelPath) {
        try {
            File modelFile = new File(modelPath);
            if (!modelFile.exists()) {
                logger.warn("Pretrained model file not found: {}", modelPath);
                return;
            }

            model = ComputationGraph.load(modelFile, true);
            targetModel = model.clone();
            targetModel.init();

            logger.info("Successfully loaded pretrained model from: {}", modelPath);
        } catch (IOException e) {
            logger.error("Failed to load pretrained model from: {}", modelPath, e);
            throw new RuntimeException("Failed to load pretrained model", e);
        }
    }

    @Override
    public void saveTrainedModel(String modelPath) {
        try {
            if (model == null) {
                logger.warn("No trained model to save");
                return;
            }

            File modelFile = new File(modelPath);
            model.save(modelFile, true);

            logger.info("Successfully saved trained model to: {}", modelPath);
        } catch (IOException e) {
            logger.error("Failed to save trained model to: {}", modelPath, e);
            throw new RuntimeException("Failed to save trained model", e);
        }
    }

    /**
     * 将系统状态转换为神经网络输入的INDArray
     */
    private INDArray convertStateToINDArray(SystemState state) {
        if (state == null) {
            return Nd4j.zeros(1, STATE_SPACE_SIZE);
        }

        double[] features = new double[STATE_SPACE_SIZE];
        int index = 0;

        // 系统状态特征提取
        features[index++] = calculateOverallHealthScore(state);
        features[index++] = calculatePerformanceScore(state);
        features[index++] = calculateErrorRate(state);
        features[index++] = calculateThroughput(state);
        features[index++] = calculateAvgResponseTime(state);
        features[index++] = calculateBlockedRate(state);
        features[index++] = calculateActiveConnections(state);
        features[index++] = calculateQueueLength(state);
        features[index++] = calculateTransactionSuccessRate(state);
        features[index++] = calculateResourceUtilization(state);

        return Nd4j.create(features).reshape(1, STATE_SPACE_SIZE);
    }

    /**
     * 计算系统整体健康得分
     */
    private double calculateOverallHealthScore(SystemState state) {
        if (state.getServiceHealthScores() == null || state.getServiceHealthScores().isEmpty()) {
            return 0.0;
        }

        return state.getServiceHealthScores().values().stream()
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0.0);
    }

    /**
     * 计算系统性能得分
     */
    private double calculatePerformanceScore(SystemState state) {
        if (state.getRealTimeTraffic() == null) {
            return 0.0;
        }

        double throughput = state.getRealTimeTraffic().getQps();
        double avgRt = state.getRealTimeTraffic().getRt();

        // 吞吐量越高，性能得分越高；响应时间越长，性能得分越低
        return Math.min(1.0, throughput / 1000.0) * 0.6 + Math.max(0.0, 1.0 - avgRt / 1000.0) * 0.4;
    }

    /**
     * 计算系统错误率
     */
    private double calculateErrorRate(SystemState state) {
        if (state.getRealTimeTraffic() == null || state.getRealTimeTraffic().getRequestCount() == 0) {
            return 0.0;
        }

        return (double) state.getRealTimeTraffic().getFailureCount() / state.getRealTimeTraffic().getRequestCount();
    }

    /**
     * 计算系统吞吐量
     */
    private double calculateThroughput(SystemState state) {
        if (state.getRealTimeTraffic() == null) {
            return 0.0;
        }

        return state.getRealTimeTraffic().getQps();
    }

    /**
     * 计算系统平均响应时间
     */
    private double calculateAvgResponseTime(SystemState state) {
        if (state.getRealTimeTraffic() == null) {
            return 0.0;
        }

        return state.getRealTimeTraffic().getRt();
    }

    /**
     * 计算系统阻塞率
     */
    private double calculateBlockedRate(SystemState state) {
        if (state.getRealTimeTraffic() == null || state.getRealTimeTraffic().getRequestCount() == 0) {
            return 0.0;
        }

        return (double) state.getRealTimeTraffic().getBlockedCount() / state.getRealTimeTraffic().getRequestCount();
    }

    /**
     * 计算系统活跃连接数
     */
    private double calculateActiveConnections(SystemState state) {
        if (state.getActiveConnections() == null || state.getActiveConnections().isEmpty()) {
            return 0.0;
        }

        return state.getActiveConnections().values().stream()
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0.0);
    }

    /**
     * 计算系统队列长度
     */
    private double calculateQueueLength(SystemState state) {
        if (state.getQueueLengths() == null || state.getQueueLengths().isEmpty()) {
            return 0.0;
        }

        return state.getQueueLengths().values().stream()
                .mapToLong(Long::longValue)
                .average()
                .orElse(0.0);
    }

    /**
     * 计算事务成功率
     */
    private double calculateTransactionSuccessRate(SystemState state) {
        if (state.getRecentTransactions() == null || state.getRecentTransactions().isEmpty()) {
            return 0.0;
        }

        long successCount = state.getRecentTransactions().values().stream()
                .filter(tx -> tx.getStatus() == com.alibaba.cloud.observability.model.TransactionChain.TransactionStatus.COMMITTED)
                .count();

        return (double) successCount / state.getRecentTransactions().size();
    }

    /**
     * 计算资源利用率
     */
    private double calculateResourceUtilization(SystemState state) {
        // 简化处理：使用活跃连接数和队列长度的平均值作为资源利用率的近似值
        double activeConnections = calculateActiveConnections(state);
        double queueLength = calculateQueueLength(state);

        return Math.min(1.0, (activeConnections + queueLength) / 100.0);
    }

    /**
     * 选择随机动作进行探索
     */
    private Action selectRandomAction(SystemState currentState) {
        ActionType[] actionTypes = ActionType.values();
        ActionType randomActionType = actionTypes[new Random().nextInt(actionTypes.length)];

        Action action = new Action();
        action.setType(randomActionType);
        action.setTargetService(currentState.getServiceTopology().getServiceName());
        action.setParameters(generateActionParameters(randomActionType, currentState));

        logger.debug("Selected random action: {} for service: {}", randomActionType, action.getTargetService());
        return action;
    }

    /**
     * 创建默认动作
     */
    private Action createDefaultAction(SystemState currentState) {
        Action action = new Action();
        action.setType(ActionType.ADJUST_LOAD_BALANCE_WEIGHTS);
        action.setTargetService(currentState.getServiceTopology().getServiceName());

        // 默认动作参数：均匀分配权重
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("weights", currentState.getServiceTopology().getServiceWeights());
        action.setParameters(parameters);

        logger.debug("Created default action: {} for service: {}", action.getType(), action.getTargetService());
        return action;
    }

    /**
     * 生成动作参数
     */
    private Map<String, Object> generateActionParameters(ActionType actionType, SystemState currentState) {
        Map<String, Object> parameters = new HashMap<>();

        switch (actionType) {
            case ADJUST_LOAD_BALANCE_WEIGHTS:
                // 生成新的负载均衡权重
                parameters.put("weights", generateNewLoadBalanceWeights(currentState));
                break;
            case MODIFY_CIRCUIT_BREAKER_THRESHOLDS:
                // 生成新的熔断阈值
                parameters.put("newThresholds", generateNewCircuitBreakerThresholds(currentState));
                break;
            case CHANGE_TRANSACTION_ISOLATION_LEVEL:
                // 选择新的事务隔离级别
                parameters.put("newIsolationLevel", selectNewTransactionIsolationLevel(currentState));
                break;
            case SCALE_SERVICE_INSTANCES:
                // 计算目标实例数量
                parameters.put("instanceCount", calculateTargetInstanceCount(currentState));
                break;
            case OPTIMIZE_TRANSACTION_TIMEOUT:
                // 计算新的事务超时时间
                parameters.put("newTimeout", calculateNewTransactionTimeout(currentState));
                break;
            case ROUTE_TRAFFIC:
                // 生成新的路由规则
                parameters.put("routingRules", generateNewRoutingRules(currentState));
                break;
            default:
                // 其他动作类型使用默认参数
                parameters.put("default", "default");
        }

        return parameters;
    }

    /**
     * 生成新的负载均衡权重
     */
    private Map<String, Double> generateNewLoadBalanceWeights(SystemState currentState) {
        Map<String, Double> currentWeights = currentState.getServiceTopology().getServiceWeights();
        Map<String, Double> newWeights = new HashMap<>(currentWeights);

        // 基于健康得分调整权重
        Map<String, Double> healthScores = currentState.getServiceHealthScores();
        if (healthScores != null && !healthScores.isEmpty()) {
            newWeights.forEach((service, weight) -> {
                double healthScore = healthScores.getOrDefault(service, 1.0);
                // 健康得分越高，权重越大（0.5倍到1.5倍之间）
                double newWeight = weight * (0.5 + healthScore * 0.5);
                newWeights.put(service, Math.max(0.1, newWeight)); // 权重不低于0.1
            });
        }

        return newWeights;
    }

    /**
     * 生成新的熔断阈值
     */
    private Map<String, Object> generateNewCircuitBreakerThresholds(SystemState currentState) {
        Map<String, Object> newThresholds = new HashMap<>();
        double errorRate = calculateErrorRate(currentState);
        double avgRt = calculateAvgResponseTime(currentState);

        // 如果错误率较高，降低熔断阈值以更快触发熔断
        if (errorRate > 0.05) {
            newThresholds.put("errorRateThreshold", Math.max(0.01, errorRate - 0.02));
            newThresholds.put("slowCallRateThreshold", Math.max(0.1, 1.0 - errorRate));
            newThresholds.put("slowCallDurationThreshold", Math.max(500L, avgRt - 200));
        } else {
            // 否则提高熔断阈值以允许更多流量
            newThresholds.put("errorRateThreshold", Math.min(0.1, errorRate + 0.03));
            newThresholds.put("slowCallRateThreshold", Math.min(0.5, 1.0 - errorRate));
            newThresholds.put("slowCallDurationThreshold", Math.min(2000L, avgRt + 300));
        }

        return newThresholds;
    }

    /**
     * 选择新的事务隔离级别
     */
    private String selectNewTransactionIsolationLevel(SystemState currentState) {
        double errorRate = calculateErrorRate(currentState);
        double transactionSuccessRate = calculateTransactionSuccessRate(currentState);

        // 如果错误率高或事务成功率低，使用更高的隔离级别
        if (errorRate > 0.05 || transactionSuccessRate < 0.95) {
            return "SERIALIZABLE"; // 最高隔离级别
        } else if (errorRate > 0.02 || transactionSuccessRate < 0.98) {
            return "REPEATABLE_READ"; // 较高隔离级别
        } else {
            return "READ_COMMITTED"; // 较低隔离级别，提供更好的性能
        }
    }

    /**
     * 计算目标实例数量
     */
    private int calculateTargetInstanceCount(SystemState currentState) {
        double throughput = calculateThroughput(currentState);
        double activeConnections = calculateActiveConnections(currentState);
        double healthScore = calculateOverallHealthScore(currentState);

        // 基于吞吐量和活跃连接数计算目标实例数量
        int targetCount = (int) Math.ceil((throughput / 1000.0) + (activeConnections / 100.0));
        
        // 根据健康得分调整实例数量
        if (healthScore < 0.6) {
            targetCount = Math.max(1, targetCount + 1); // 健康状况差，增加实例
        } else if (healthScore > 0.9 && targetCount > 1) {
            targetCount = targetCount - 1; // 健康状况好，减少实例
        }

        return Math.max(1, targetCount); // 至少保留1个实例
    }

    /**
     * 计算新的事务超时时间
     */
    private long calculateNewTransactionTimeout(SystemState currentState) {
        double avgRt = calculateAvgResponseTime(currentState);
        double transactionSuccessRate = calculateTransactionSuccessRate(currentState);

        // 如果响应时间长或事务成功率低，增加超时时间
        if (avgRt > 1000 || transactionSuccessRate < 0.95) {
            return (long) Math.max(2000, avgRt * 2); // 超时时间至少为响应时间的2倍
        } else {
            return (long) Math.max(1000, avgRt * 1.5); // 超时时间为响应时间的1.5倍
        }
    }

    /**
     * 生成新的路由规则
     */
    private Map<String, Object> generateNewRoutingRules(SystemState currentState) {
        Map<String, Object> routingRules = new HashMap<>();
        Map<String, Double> healthScores = currentState.getServiceHealthScores();

        if (healthScores != null && !healthScores.isEmpty()) {
            // 将流量路由到健康得分高的服务
            List<Map.Entry<String, Double>> sortedServices = healthScores.entrySet().stream()
                    .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                    .collect(Collectors.toList());

            // 前50%健康的服务接收80%的流量，其余接收20%
            int splitIndex = sortedServices.size() / 2;
            for (int i = 0; i < sortedServices.size(); i++) {
                String service = sortedServices.get(i).getKey();
                double weight = i < splitIndex ? 0.8 / splitIndex : 0.2 / (sortedServices.size() - splitIndex);
                routingRules.put(service, weight);
            }
        }

        return routingRules;
    }
}