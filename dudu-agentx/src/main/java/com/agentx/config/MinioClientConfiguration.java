package com.agentx.config;

import io.minio.MinioClient;
import io.minio.http.HttpUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioClientConfiguration {

    @Value("${minio.endpoint:}")
    private String endpoint;

    @Value("${minio.accessKey:}")
    private String accessKey;

    @Value("${minio.secretKey:}")
    private String secretKey;

    @Bean
    public MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint(endpoint)
                .httpClient(HttpUtils.newDefaultHttpClient(
                        5000, 5000, 5000))
                .credentials(accessKey, secretKey)
                .build();
    }
}
