package com.spring.agentscope2.demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.model.Model;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import io.agentscope.harness.agent.HarnessAgent;

import java.nio.file.Paths;

public class MemoryDemo {
    public static void main(String[] args) {
        Model model = OpenAIChatModel.builder()
                .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .stream(true)
                .formatter(new OpenAIChatFormatter())
                .modelName("glm-5.4").build();

        // 只要配了 workspace + model,默认就启用:两层长期记忆 + 后台维护;
        HarnessAgent agent = HarnessAgent.builder()
                .name("memoryDemo")
                .sysPrompt("You are a assistant.")
                .model(model)
                .workspace(Paths.get(".agentscope/workspace"))
                .build();

        RuntimeContext ctx = RuntimeContext.builder()
                .sessionId("demo-session").userId("niulx").build();

        System.out.println("pre:" + agent.call(new UserMessage("My name is niulx and I'm a software engineer."), ctx).block().getTextContent());

        //新建一个agent，模拟应用重启，或者请求到集群中另外一台机器上。
        agent = HarnessAgent.builder()
                .name("memoryDemo")
                .sysPrompt("You are a assistant.")
                .model(model)
                .workspace(Paths.get(".agentscope/workspace"))
                .build();

        // 同一 (userId, sessionId):第一轮状态被 AgentStateStore 自动恢复
        System.out.println(agent.call(new UserMessage("我叫什么?我是干啥的?"), ctx).block().getTextContent());
    }
}