package com.spring.agentscope.demo;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.OpenAIChatModel;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;

import java.time.Duration;

/**
 * AgentScope 调用 MCP Server (SSE) 的示例。
 * <p>
 * 前置条件：先启动 mcp-server-sse 模块（端口 8003），提供天气查询工具 getWeather。
 * <p>
 * 本示例通过 AgentScope 的 McpClientBuilder 以 SSE 方式连接到 MCP Server，
 * 然后注册其暴露的工具（getWeather），让 ReActAgent 能够自动调用该工具来回答天气相关问题。
 */
public class McpClientDemo {

    public static void main(String[] args) {
        String apiKey = "sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1";

        // 1. 通过 SSE 传输方式连接到 MCP Server（mcp-server-sse 模块，端口 8003）
        McpClientWrapper mcpClient = McpClientBuilder.create("weather-mcp")
                .sseTransport("http://127.0.0.1:8003/sse")
                .timeout(Duration.ofSeconds(30))
                .buildAsync()
                .block();

        System.out.println("✅ 已成功连接到 MCP Server (SSE)");

        // 2. 创建 Toolkit 并注册 MCP 客户端中的所有工具
        Toolkit toolkit = new Toolkit();
        toolkit.registerMcpClient(mcpClient).block();

        // 打印已注册的工具
        System.out.println("📦 已注册的工具列表: " + toolkit.getToolNames());

        // 3. 创建 ReActAgent，配置模型与工具
        ReActAgent agent = ReActAgent.builder()
                .name("WeatherAssistant")
                .sysPrompt("你是一个天气助手，可以帮用户查询各个城市的天气信息。请使用工具来获取天气数据。")
                .model(OpenAIChatModel.builder()
                        .apiKey(apiKey)
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .modelName("glm-5.4")
                        .build())
                .toolkit(toolkit)
                .memory(new InMemoryMemory())
                .build();

        // 4. 发送消息，让 Agent 调用 MCP 工具查询天气
        System.out.println("\n--- 第1轮对话 ---");
        Msg msg1 = Msg.builder()
                .textContent("北京今天天气怎么样？")
                .build();
        Msg reply1 = agent.call(msg1).block();
        System.out.println("用户: 北京今天天气怎么样？");
        System.out.println("Agent: " + reply1.getTextContent());

        // 第2轮对话 - 查询另一个城市
        System.out.println("\n--- 第2轮对话 ---");
        Msg msg2 = Msg.builder()
                .textContent("深圳呢？")
                .build();
        Msg reply2 = agent.call(msg2).block();
        System.out.println("用户: 深圳今天天气怎么样呢？");
        System.out.println("Agent: " + reply2.getTextContent());

        // 5. 清理资源
        toolkit.removeMcpClient("weather-mcp").block();
        System.out.println("\n🔌 已断开 MCP 连接");
    }
}
