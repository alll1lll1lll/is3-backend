package ru.itmo.is2.storage;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Service;

import io.minio.BucketExistsArgs;
import io.minio.CopyObjectArgs;
import io.minio.CopySource;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.exception.StorageException;

@Slf4j
@Service
public class MinioFileStorageService implements FileStorageService {
    private final MinioStorageProperties properties;
    private final MinioClient client;
    private final AtomicBoolean bucketReady = new AtomicBoolean(false);

    public MinioFileStorageService(MinioStorageProperties properties) {
        this.properties = properties;
        OkHttpClient httpClient = new OkHttpClient.Builder()
                .connectTimeout(properties.getConnectTimeoutMs(), TimeUnit.MILLISECONDS)
                .writeTimeout(properties.getWriteTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(properties.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();
        this.client = MinioClient.builder()
                .endpoint(properties.getEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .httpClient(httpClient)
                .build();
    }

    @Override
    public void uploadStaging(String stagingKey, byte[] content, String contentType) {
        ensureBucketExists();
        String mediaType = contentType == null || contentType.isBlank()
                ? "application/octet-stream"
                : contentType;
        try (InputStream stream = new ByteArrayInputStream(content)) {
            client.putObject(PutObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(stagingKey)
                    .stream(stream, content.length, -1)
                    .contentType(mediaType)
                    .build());
            log.atDebug()
                    .setMessage("Uploaded staging object to MinIO")
                    .addKeyValue("bucket", properties.getBucket())
                    .addKeyValue("key", stagingKey)
                    .addKeyValue("size", content.length)
                    .log();
        } catch (Exception e) {
            bucketReady.set(false);
            throw new StorageException("File storage (MinIO) is unavailable during upload: " + e.getMessage(), e);
        }
    }

    @Override
    public void promoteToCommitted(String stagingKey, String committedKey) {
        try {
            client.copyObject(CopyObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(committedKey)
                    .source(CopySource.builder()
                            .bucket(properties.getBucket())
                            .object(stagingKey)
                            .build())
                    .build());
            deleteQuietly(stagingKey);
            log.atDebug()
                    .setMessage("Promoted MinIO object from staging to committed")
                    .addKeyValue("stagingKey", stagingKey)
                    .addKeyValue("committedKey", committedKey)
                    .log();
        } catch (Exception e) {
            bucketReady.set(false);
            throw new StorageException("File storage (MinIO) failed during commit: " + e.getMessage(), e);
        }
    }

    @Override
    public void deleteQuietly(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return;
        }
        try {
            client.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .build());
            log.atDebug()
                    .setMessage("Removed object from MinIO")
                    .addKeyValue("key", objectKey)
                    .log();
        } catch (Exception e) {
            log.atWarn()
                    .setMessage("Failed to remove object from MinIO during cleanup")
                    .addKeyValue("key", objectKey)
                    .addKeyValue("reason", e.getMessage())
                    .log();
        }
    }

    @Override
    public StoredFile download(String objectKey) {
        try (GetObjectResponse response = client.getObject(GetObjectArgs.builder()
                .bucket(properties.getBucket())
                .object(objectKey)
                .build())) {
            byte[] bytes = response.readAllBytes();
            String contentType = response.headers().get("Content-Type");
            return new StoredFile(bytes, contentType != null ? contentType : "application/octet-stream");
        } catch (ErrorResponseException e) {
            if ("NoSuchKey".equalsIgnoreCase(e.errorResponse().code())
                    || "NoSuchBucket".equalsIgnoreCase(e.errorResponse().code())) {
                throw ResourceNotFoundException.of("Import file not found in storage");
            }
            throw new StorageException("Failed to download file from MinIO: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new StorageException("File storage (MinIO) is unavailable during download: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean exists(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return false;
        }
        try {
            client.statObject(StatObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .build());
            return true;
        } catch (ErrorResponseException e) {
            if ("NoSuchKey".equalsIgnoreCase(e.errorResponse().code())
                    || "NoSuchBucket".equalsIgnoreCase(e.errorResponse().code())) {
                return false;
            }
            throw new StorageException("Failed to stat object in MinIO: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new StorageException("File storage (MinIO) is unavailable: " + e.getMessage(), e);
        }
    }

    private void ensureBucketExists() {
        if (bucketReady.get()) {
            return;
        }
        synchronized (this) {
            if (bucketReady.get()) {
                return;
            }
            try {
                boolean exists = client.bucketExists(BucketExistsArgs.builder()
                        .bucket(properties.getBucket())
                        .build());
                if (!exists) {
                    client.makeBucket(MakeBucketArgs.builder()
                            .bucket(properties.getBucket())
                            .build());
                    log.atInfo()
                            .setMessage("Created MinIO bucket")
                            .addKeyValue("bucket", properties.getBucket())
                            .log();
                }
                bucketReady.set(true);
            } catch (Exception e) {
                throw new StorageException("File storage (MinIO) is unavailable: " + e.getMessage(), e);
            }
        }
    }
}
