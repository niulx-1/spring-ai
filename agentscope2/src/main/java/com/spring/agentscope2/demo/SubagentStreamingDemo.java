package com.spring.agentscope2.demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEndEvent;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.AgentStartEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.event.ToolCallStartEvent;
import io.agentscope.core.event.ToolResultEndEvent;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.model.Model;
import io.agentscope.core.state.InMemoryAgentStateStore;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.subagent.SubagentDeclaration;

/**
 * 父代理派生子代理，子代理的中间事件经 SubagentEventBus 实时转发进父事件流，
 * 每个子事件带 source 路径（如 "main/researcher"）。
 */
public class SubagentStreamingDemo {

    private static String lastTextSource = null;

    public static void main(String[] args) {

        Model model = OpenAIChatModel.builder()
                .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .stream(true)
                .formatter(new OpenAIChatFormatter())
                .modelName("glm-5.4").build();

        HarnessAgent agent =
                HarnessAgent.builder()
                        .name("orchestrator")
                        .sysPrompt(
                                "你是一名协调者（Orchestrator）。当用户提出问题时，请派生（spawn）出研究员子代理去进行调查，随后对调查结果进行总结。")
                        .model(model)
                        .subagent(
                                SubagentDeclaration.builder()
                                        .name("researcher")
                                        .description(
                                                "研究专家。当用户需要对某个主题进行深入调查时使用。")
                                        .inlineAgentsBody(
                                                "你是一名研究助理。请对给定的主题进行调查，并提供一个简洁的总结，包含关键发现。")
                                        .persistSession(true)   // 确定性 key，可跨调用续聊
                                        .build())
                        .stateStore(new InMemoryAgentStateStore())
                        .build();

        RuntimeContext ctx =
                RuntimeContext.builder().sessionId("demo-subagent-stream").build();

        agent.streamEvents(
                        new UserMessage("LLM 的最新趋势是什么？"), ctx)
                .doOnNext(SubagentStreamingDemo::handleEvent)
                // ⚠️ .blockLast() 仅因这里是 main() 方法才允许；业务代码请保持响应式
                .blockLast();
        System.out.println();
    }

    private static void handleEvent(AgentEvent event) {
        String source = event.getSource();          // null = 父代理事件
        String prefix = (source != null) ? "[" + source + "] " : "";

        if (event instanceof AgentStartEvent e) {
            lastTextSource = null;
            if (source != null) {
                System.out.printf("%n── child agent started: %s ──%n", source);
            } else {
                System.out.printf("[AGENT_START] agent=%s%n", e.getName());
            }
        } else if (event instanceof TextBlockDeltaEvent e) {
            String current = source != null ? source : "__parent__";
            if (!current.equals(lastTextSource)) {   // 换"说话人"时换行
                System.out.println();
                System.out.print(prefix);
                lastTextSource = current;
            }
            System.out.print(e.getDelta());
        } else if (event instanceof ToolCallStartEvent e) {
            lastTextSource = null;
            System.out.printf("%n%s[TOOL_CALL] %s%n", prefix, e.getToolCallName());
        } else if (event instanceof ToolResultEndEvent e) {
            lastTextSource = null;
            System.out.printf("%s[TOOL_RESULT_END] state=%s%n", prefix, e.getState());
        } else if (event instanceof AgentEndEvent) {
            lastTextSource = null;
            if (source != null) {
                System.out.printf("%n── child agent finished: %s ──%n", source);
            } else {
                System.out.println("\n[AGENT_END]");
            }
        }
    }

}
