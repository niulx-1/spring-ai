package com.spring.agentscope2.demo;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.skill.repository.ClasspathSkillRepository;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;

import java.io.IOException;

public class SkillDemo {

    public static void main(String[] args) throws IOException {

        // 第二个参数 writeable=false，只读打开本地技能目录
        ClasspathSkillRepository skillRepo = new ClasspathSkillRepository("skills");

        ReActAgent agent = ReActAgent.builder()
                .name("Reporter")
                .sysPrompt("You are a assistant. Use available skills.")
                .model(OpenAIChatModel.builder()
                        .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .modelName("glm-5.4").build())
                .toolkit(new Toolkit())
                .skillRepository(skillRepo)   // 1.0 这里写 .skillBox(skillBox)
                .build();

        Msg reply = agent.call(new UserMessage("你都有哪些技能？")).block();
        assert reply != null;
        System.out.println(reply.getTextContent());
    }
}
