package com.spring.agentscope.controller;

import com.alibaba.fastjson2.JSON;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.OpenAIChatModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/structured")
public class StructuredOutputController {


    @GetMapping("/chat")
    public String chat() {
        // 创建 Agent
        ReActAgent agent = ReActAgent.builder().name("AnalysisAgent").sysPrompt("You are an intelligent analysis assistant. " + "Analyze user requests and provide structured responses.").
                model(OpenAIChatModel.builder()
                        .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .modelName("gpt-6.1-sol")
                        .build()).build();

        // 提取联系人信息
        ContactInfo contactInfo = extractContactInfo(agent);
        System.out.println("Name: " + contactInfo.name);
        System.out.println("Email: " + contactInfo.email);
        System.out.println("Phone: " + contactInfo.phone);
        System.out.println("Company: " + contactInfo.company);
        return JSON.toJSONString(contactInfo);
    }

    private static ContactInfo extractContactInfo(ReActAgent agent) {
        Msg userMsg = Msg.builder().role(MsgRole.USER).content(TextBlock.builder().text("Extract contact info: Please contact niulx at niulx@qq.com, " + "phone +1-555-1234-0000, company niulx.").build()).build();

        Msg result = agent.call(userMsg, ContactInfo.class).block();
        return result.getStructuredData(ContactInfo.class);
    }

    /**
     * 联系人信息
     */
    public static class ContactInfo {
        public String name;
        public String email;
        public String phone;
        public String company;
    }
}
