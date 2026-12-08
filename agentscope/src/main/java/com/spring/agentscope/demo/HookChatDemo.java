package com.spring.agentscope.demo;

import com.spring.agentscope.hook.LoggingHook;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.OpenAIChatModel;

public class HookChatDemo {

    public static void main(String[] args) {

        // 创建 Agent
        ReActAgent agent = ReActAgent.builder()
                .name("Assistant")
                .sysPrompt("You are a helpful AI assistant. Remember what the user tells you.")
                .model(OpenAIChatModel.builder()
                        .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .modelName("gpt-6.1-sol")
                        .build())
                .hook(new LoggingHook())
                .build();


        Msg message = agent.call(Msg.builder()
                .role(MsgRole.USER)
                .content(TextBlock.builder().text("My name is niulx and I'm a software engineer.").build())
                .build()).block();

        System.out.println(message.getTextContent());


    }
}
