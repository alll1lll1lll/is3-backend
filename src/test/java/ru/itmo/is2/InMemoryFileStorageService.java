package ru.itmo.is2;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.exception.StorageException;
import ru.itmo.is2.storage.FileStorageService;

@Primary
@Service
public class InMemoryFileStorageService implements FileStorageService {
    private final Map<String, StoredFile> objects = new ConcurrentHashMap<>();
    private final AtomicBoolean failUploads = new AtomicBoolean(false);
    private final AtomicBoolean failCommits = new AtomicBoolean(false);

    public void setFailUploads(boolean fail) {
        failUploads.set(fail);
    }

    public void setFailCommits(boolean fail) {
        failCommits.set(fail);
    }

    public void reset() {
        failUploads.set(false);
        failCommits.set(false);
        objects.clear();
    }

    public Set<String> keys() {
        return Set.copyOf(objects.keySet());
    }

    public int count() {
        return objects.size();
    }

    @Override
    public void uploadStaging(String stagingKey, byte[] content, String contentType) {
        if (failUploads.get()) {
            throw new StorageException("Simulated MinIO outage during staging upload");
        }
        objects.put(stagingKey, new StoredFile(content.clone(), contentType));
    }

    @Override
    public void promoteToCommitted(String stagingKey, String committedKey) {
        if (failCommits.get()) {
            throw new StorageException("Simulated MinIO outage during commit");
        }
        StoredFile staged = objects.get(stagingKey);
        if (staged == null) {
            throw new StorageException("Staging key missing: " + stagingKey);
        }
        objects.put(committedKey, staged);
        objects.remove(stagingKey);
    }

    @Override
    public void deleteQuietly(String objectKey) {
        if (objectKey != null) {
            objects.remove(objectKey);
        }
    }

    @Override
    public StoredFile download(String objectKey) {
        StoredFile file = objects.get(objectKey);
        if (file == null) {
            throw ResourceNotFoundException.of("Import file not found in storage");
        }
        return file;
    }

    @Override
    public boolean exists(String objectKey) {
        return objectKey != null && objects.containsKey(objectKey);
    }
}
