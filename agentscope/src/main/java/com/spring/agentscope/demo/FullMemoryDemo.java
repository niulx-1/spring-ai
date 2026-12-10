package com.spring.agentscope.demo;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.formatter.openai.OpenAIChatFormatter;
import io.agentscope.core.memory.autocontext.AutoContextConfig;
import io.agentscope.core.memory.autocontext.AutoContextHook;
import io.agentscope.core.memory.autocontext.AutoContextMemory;
import io.agentscope.core.memory.bailian.BailianLongTermMemory;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.OpenAIChatModel;
import io.agentscope.core.session.JsonSession;
import io.agentscope.core.session.Session;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.file.ReadFileTool;
import io.agentscope.core.tool.file.WriteFileTool;

import java.nio.file.Path;
import java.nio.file.Paths;

public class FullMemoryDemo {

    public static void main(String[] args) {

        OpenAIChatModel chatModel = OpenAIChatModel.builder()
                .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .modelName("glm-5.4")
                .stream(true)
                .formatter(new OpenAIChatFormatter()).build();

        // 1. 长期记忆：跨会话语义检索
        BailianLongTermMemory longTermMemory = BailianLongTermMemory.builder()
                .userId("niulx")           // 关键：每个用户一个隔离的记忆空间
                .apiKey("sk-dcebc45c03b04c6e85391abb2264e594")
                .memoryLibraryId("8553b56bbeb9451295e49a09d8c26ee3")
                .build();

        // 2. 短期记忆：AutoContextMemory（自动上下文压缩）
        // 当短期消息超过 token 上限时，自动总结早期消息以节省 token
        AutoContextConfig autoContextConfig = AutoContextConfig.builder()
                .tokenRatio(0.8)        // 触发压缩的阈值比例
                .lastKeep(20)            // 最近保留的消息数
                .msgThreshold(50)      // 触发压缩的消息数量
                .build();
        AutoContextMemory memory = new AutoContextMemory(autoContextConfig, chatModel);

        // 3. 工具集
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new ReadFileTool());
        toolkit.registerTool(new WriteFileTool());

        // 4. 完整 Agent 配置
        ReActAgent agent = ReActAgent.builder()
                .name("Assistant")
                .sysPrompt("You are a helpful AI assistant")
                .model(chatModel)
                .memory(memory)
                .maxIters(50)
//                .longTermMemory(longTermMemory)
//                .longTermMemoryMode(LongTermMemoryMode.STATIC_CONTROL)  // 也可以用 BOTH
                .enablePlan()                          // 启用计划模块
                .toolkit(toolkit)
                .hook(new AutoContextHook())          // 自动上下文压缩 Hook
                .build();

        // 5. Session 持久化
        String sessionId = "user_niulx_session";
        Path sessionPath = Paths.get(System.getProperty("user.home"),
                ".agentscope", "examples", "sessions");
        System.out.println("sessionPath:" + sessionPath);
        Session session = new JsonSession(sessionPath);
        agent.loadIfExists(session, sessionId);  // 恢复短期记忆

        // 6. 多轮交互循环
        try {
            // ...用户输入循环...
            Msg userMsg = Msg.builder()
                    .role(MsgRole.USER)
                    .content(TextBlock.builder().text("介绍下java").build())
                    .build();
            Msg response = agent.call(userMsg).block();
            agent.saveTo(session, sessionId);  // 保存短期记忆 + 工具状态

        } catch (Throwable e) {
            agent.saveTo(session, sessionId);  // 异常时也保存
        }
    }
}
