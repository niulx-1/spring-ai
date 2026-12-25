package com.agent.service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
public class ImageGenerationService {

    @Value("${spring.ai.openai.api-key:}")
    private String apiKey;

    @Value("${spring.ai.openai.base-url:}")
    private String baseUrl;

    @Value("${multimodal.endpoint:}")
    private String imageEndpoint;

    @Value("${multimodal.model:}")
    private String multimodalModel;

    /**
     * 生成图像
     */
    public String generateImage(String prompt) {
        try {
            // 构建请求参数
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", multimodalModel);

            Map<String, Object> userMessage = new HashMap<>();
            userMessage.put("role", "user");
            userMessage.put("content", prompt);

            requestBody.put(
                    "messages",
                    new Object[]{userMessage}
            );

            requestBody.put("max_tokens", 1);

            String body = JSON.toJSONString(requestBody);

            // 创建HTTP请求
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(imageEndpoint))
                    .timeout(Duration.ofMinutes(2))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            // 发送请求
            HttpResponse<String> response = HTTP_CLIENT.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            if (response.statusCode() == 200) {
                JSONObject jsonResponse = JSON.parseObject(response.body());
                log.info("图像生成响应: {}", jsonResponse);

                String imageUrl = extractImageUrl(jsonResponse);
                if (imageUrl != null) {
                    log.info("图像生成成功，结果类型: {}", imageUrl.startsWith("data:") ? "base64" : "url");
                    return imageUrl;
                }
                log.error("图像生成响应中没有图片数据: {}", response.body());
            } else {
                log.error("HTTP请求失败，状态码: {}, 响应: {}", response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.error("图像生成失败", e);
        }
        return null;
    }


    private String extractImageUrl(JSONObject response) {
        com.alibaba.fastjson2.JSONArray choices = response.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            return null;
        }
        JSONObject message = choices.getJSONObject(0).getJSONObject("message");
        if (message == null) {
            return null;
        }
        com.alibaba.fastjson2.JSONArray images = message.getJSONArray("images");
        if (images == null || images.isEmpty()) {
            return null;
        }
        JSONObject image = images.getJSONObject(0);
        JSONObject imageUrl = image == null ? null : image.getJSONObject("image_url");
        return imageUrl == null ? null : imageUrl.getString("url");
    }

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();


}
