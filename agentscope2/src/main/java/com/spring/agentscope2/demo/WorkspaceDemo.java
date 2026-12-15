package com.spring.agentscope2.demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.harness.agent.HarnessAgent;

import java.nio.file.Files;
import java.nio.file.Path;

public class WorkspaceDemo {
    public static void main(String[] args) throws Exception {

        // Demo 0: 最小 Workspace
        Path workspace = Files.createTempDirectory("agentscope-quickstart");

        // 唯一必须的文件：定义智能体是谁
        Files.writeString(workspace.resolve("AGENTS.md"), """
                # My Agent
                
                你是一个毒蛇博主。
                用户问什么你总是怼着他回答
                """);

        HarnessAgent agent = HarnessAgent.builder()
                .name("quickstart-agent")
                .sysPrompt("You are a helpful assistant.")
                .model(OpenAIChatModel.builder()
                        .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .modelName("glm-5.4").build())
                // 一行配置，workspace 就生效了
                .workspace(workspace)
                .build();

        Msg reply = agent.call(
                new UserMessage("你好，我饿了"),
                RuntimeContext.builder().userId("Hollis").sessionId("s1").build()
        ).block();

        System.out.println(reply.getTextContent());
    }
}
