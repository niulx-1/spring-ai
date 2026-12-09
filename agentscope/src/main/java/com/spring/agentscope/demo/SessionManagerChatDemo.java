package com.spring.agentscope.demo;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.formatter.openai.OpenAIChatFormatter;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.OpenAIChatModel;
import io.agentscope.core.session.JsonSession;
import io.agentscope.core.session.Session;
import io.agentscope.core.session.SessionManager;

import java.nio.file.Path;
import java.nio.file.Paths;

public class SessionManagerChatDemo {

    public static void main(String[] args) {
        String apiKey = "sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1";
        String sessionId = "user_niulx_session";

        // 1. 创建 Session（JSON文件持久化）
        Path sessionPath = Paths.get(System.getProperty("user.home"),
                ".agentscope", "examples", "sessions");
        Session session = new JsonSession(sessionPath);

        // 2. 创建 Agent 组件
        InMemoryMemory memory = new InMemoryMemory();

        ReActAgent agent = ReActAgent.builder()
                .name("Assistant")
                .sysPrompt("You are a helpful AI assistant with persistent memory. ")
                .model(OpenAIChatModel.builder()
                        .apiKey(apiKey)
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .modelName("glm-5.4")
                        .build())
                .memory(memory)
                .build();

        // === 加载会话 ===
        SessionManager sessionManager = SessionManager.forSessionId(sessionId)
                .withSession(new JsonSession(Path.of("sessions")))
                .addComponent(agent);

        sessionManager.loadIfExists();  // 存在则加载，不存在则什么都不做

        // 4. 发送新消息（延续之前的对话上下文）
        Msg userMsg = Msg.builder()
                .role(MsgRole.USER)
                .content(TextBlock.builder().text("What's my name and what do I do?").build())
                .build();

        Msg response = agent.call(userMsg).block();
        System.out.println("Agent: " + response.getTextContent());

        // 5. 保存会话（下次启动时可恢复）
        sessionManager.saveSession();
        System.out.println("Session saved. Messages in memory: " + memory.getMessages().size());
    }
}
