package com.alibaba.cloud.observability.service;

import com.alibaba.cloud.observability.model.Action;
import com.alibaba.cloud.observability.model.SystemState;

import java.util.List;

/**
 * 强化学习服务接口
 * 负责训练模型、预测优化动作并评估动作效果
 */
public interface ReinforcementLearningService {
    /**
     * 根据当前系统状态预测最佳优化动作
     * @param currentState 当前系统状态
     * @return 最佳优化动作
     */
    Action predictBestAction(SystemState currentState);

    /**
     * 批量预测优化动作
     * @param currentState 当前系统状态
     * @param numberOfActions 需要预测的动作数量
     * @return 优化动作列表
     */
    List<Action> predictBatchActions(SystemState currentState, int numberOfActions);

    /**
     * 训练强化学习模型
     * @param stateHistory 系统状态历史
     * @param actionHistory 动作历史
     * @param rewardHistory 奖励历史
     */
    void trainModel(List<SystemState> stateHistory, List<Action> actionHistory, List<Double> rewardHistory);

    /**
     * 评估动作效果并计算奖励值
     * @param previousState 执行动作前的系统状态
     * @param currentState 执行动作后的系统状态
     * @param action 执行的动作
     * @return 奖励值
     */
    double evaluateActionEffect(SystemState previousState, SystemState currentState, Action action);

    /**
     * 加载预训练模型
     * @param modelPath 模型文件路径
     */
    void loadPretrainedModel(String modelPath);

    /**
     * 保存训练好的模型
     * @param modelPath 模型文件路径
     */
    void saveTrainedModel(String modelPath);

    /**
     * 初始化强化学习模型
     */
    void initializeModel();
}