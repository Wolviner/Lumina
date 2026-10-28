package com.Lumina.configuration;

import io.minio.MinioClient;
import io.minio.MinioAsyncClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {

    @Value("${storage.endpoint}")
    private String endpoint;

    @Value("${storage.access-key}")
    private String accessKey;

    @Value("${storage.secret-key}")
    private String secretKey;

    @Value("${storage.region:us-east-1}")
    private String region;

    @Value("${storage.request-timeout-seconds:300}")
    private long requestTimeout;

    private okhttp3.OkHttpClient storageHttp() {
        return new okhttp3.OkHttpClient.Builder().callTimeout(java.time.Duration.ofSeconds(requestTimeout))
                .readTimeout(java.time.Duration.ofSeconds(60)).writeTimeout(java.time.Duration.ofSeconds(60)).build();
    }

    @Bean
    @org.springframework.context.annotation.Primary
    public MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .region(region).httpClient(storageHttp())
                .build();
    }

    @Bean
    public MinioAsyncClient multipartClient() {
        return MinioAsyncClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).region(region).httpClient(storageHttp()).build();
    }

    @Bean("browserStorage")
    public MinioClient browserStorage(@Value("${storage.public-endpoint:${storage.endpoint}}") String publicEndpoint) {
        // The browser hostname is part of the signature; never rewrite a signed URL after signing.
        return MinioClient.builder().endpoint(publicEndpoint).credentials(accessKey, secretKey).region(region).httpClient(storageHttp()).build();
    }
}
