package com.spring.mcp;

import com.spring.mcp.service.GoodsService;
import com.spring.mcp.service.OrderService;
import com.spring.mcp.service.TradeService;
import com.spring.mcp.service.WeatherService;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class McpServerStreamableApplication {

    public static void main(String[] args) {
        SpringApplication.run(McpServerStreamableApplication.class, args);
    }

    @Bean
    public ToolCallbackProvider weatherTools(WeatherService weatherService, GoodsService goodsService, OrderService orderService, TradeService tradeService) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(weatherService, goodsService, orderService, tradeService)
                .build();
    }
}
