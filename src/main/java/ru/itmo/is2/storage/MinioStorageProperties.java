package ru.itmo.is2.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.storage.minio")
public class MinioStorageProperties {
    private boolean enabled = true;
    private String endpoint = "http://localhost:9000";
    private String accessKey = "minioadmin";
    private String secretKey = "minioadmin";
    private String bucket = "is3-imports";
    private long connectTimeoutMs = 5000;
    private long writeTimeoutMs = 10000;
    private long readTimeoutMs = 10000;
}
