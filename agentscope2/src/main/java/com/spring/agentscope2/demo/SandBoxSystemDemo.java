package com.spring.agentscope2.demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.sandbox.impl.docker.DockerFilesystemSpec;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class SandBoxSystemDemo {
    public static void main(String[] args) throws IOException {

        Path workspace = Files.createTempDirectory("niulxDemo");

        HarnessAgent agent = HarnessAgent.builder()
                .name("code-agent")
                .model(OpenAIChatModel.builder()
                        .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .stream(true)
                        .modelName("glm-5.4").build())
                .workspace(workspace)
                .filesystem(new DockerFilesystemSpec()
                        .image("ubuntu:latest"))
                .build();

        agent.call("创建 hello.txt 写入 hi，然后执行 cat hello.txt", RuntimeContext.builder()
                .userId("Hollis")
                .sessionId("c1")
                .build()).block();
    }
}
