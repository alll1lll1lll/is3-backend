package ru.itmo.is2.storage;

public interface FileStorageService {
    record StoredFile(byte[] content, String contentType) {
    }

    void uploadStaging(String stagingKey, byte[] content, String contentType);

    void promoteToCommitted(String stagingKey, String committedKey);

    void deleteQuietly(String objectKey);

    StoredFile download(String objectKey);

    boolean exists(String objectKey);
}
