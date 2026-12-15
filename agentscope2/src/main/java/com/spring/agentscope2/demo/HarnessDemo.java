package com.spring.agentscope2.demo;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import io.agentscope.harness.agent.HarnessAgent;

public class HarnessDemo {

    public static void main(String[] args) {

        var model = OpenAIChatModel.builder()
                .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .stream(true)
                .formatter(new OpenAIChatFormatter())
                .modelName("glm-5.4").build();

        HarnessAgent harnessAgent = HarnessAgent.builder()
                .name("coder")
                .model(model)
                .sysPrompt("你是一名 Java 专家，回答简洁。")
                .build();

        Msg reply = harnessAgent.call("帮我写一个快速排序", RuntimeContext.empty()).block();
        System.out.println(reply.getTextContent());
    }
}
