package com.agent.agent.ppt.strategy;


import com.agent.entity.AiPptInst;
import com.agent.entity.vo.UpdateAnswerRequest;
import com.agent.enums.PptInstStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Sinks;

/**
 * 失败状态策略
 */
@Slf4j
public class FailedStrategy implements PptStateStrategy {

    private static final PptInstStatus TARGET_STATUS = PptInstStatus.FAILED;

    @Override
    public void execute(AiPptInst inst, Sinks.Many<String> sink, String query,
                        StringBuilder thinkingBuffer, PptStateStrategyContext context) {
        log.info("执行失败状态策略: status={}, errorMsg={}", PptInstStatus.fromCode(inst.getStatus()), inst.getErrorMsg());

        // 获取错误信息
        String errorMsg = inst.getErrorMsg();

        // 上游模型已失败时，不再调用模型生成失败说明，避免把一次故障放大成第二次模型请求。
        String fallbackMsg = StringUtils.hasText(errorMsg)
                ? PptFailureMessages.sanitize(errorMsg)
                : "PPT生成失败，请重试";
        sink.tryEmitNext(context.createErrorResponse("PPT_GENERATION_FAILED", fallbackMsg, ""));
        sink.tryEmitNext(context.createTextResponse(fallbackMsg));
        saveResultToSession(context, inst, fallbackMsg, thinkingBuffer);
        sink.tryEmitComplete();
    }

    @Override
    public PptInstStatus getTargetStatus() {
        return TARGET_STATUS;
    }

    /**
     * 保存结果到会话
     */
    private void saveResultToSession(PptStateStrategyContext context, AiPptInst inst,
                                     String result, StringBuilder thinkingBuffer) {
        if (context.getSessionService() == null || context.getCurrentSessionId() == null) {
            return;
        }

        try {
            UpdateAnswerRequest request = UpdateAnswerRequest.builder()
                    .id(context.getCurrentSessionId())
                    .answer(result)
                    .thinking(thinkingBuffer.toString())
                    .build();
            context.getSessionService().updateAnswer(request);
            String conversationId = inst != null ? inst.getConversationId() : context.getCurrentConversationId();
            log.info("PPT生成失败结果已保存到会话: conversationId={}", conversationId);
        } catch (Exception e) {
            log.error("保存结果到会话失败", e);
        }
    }
}
