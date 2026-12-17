package com.spring.agentscope2.demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.UserMessage;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import io.agentscope.harness.agent.HarnessAgent;

import java.nio.file.Files;
import java.nio.file.Path;

public class LocalFileSystemDemo {
    public static void main(String[] args) throws Exception {

        Path workspace = Files.createTempDirectory("niulxDemo");

        // 可选：在工作区放一个 AGENTS.md，agent 启动时会读它作为人设/规范文件
        Files.writeString(workspace.resolve("AGENTS.md"),
                "You are a helpful assistant. Keep answers under two sentences.");

        HarnessAgent agent = HarnessAgent.builder()
                .name("demo-agent")
                .model(OpenAIChatModel.builder()
                        .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .stream(true)
                        .formatter(new OpenAIChatFormatter())
                        .modelName("glm-5.4").build())
                .workspace(workspace)
                // .filesystem(...) 省略 = 模式 3：本地 + shell
                .build();

        RuntimeContext ctx = RuntimeContext.builder()
                .userId("niulx")
                .sessionId("s1")
                .build();

        var reply = agent.call(
                new UserMessage("创建 hello.txt 写入 hi，然后执行 cat hello.txt"), ctx).block();
        System.out.println(reply.getTextContent());
    }
}
