package ru.itmo.is2.tx2pc;

import ru.itmo.is2.storage.FileStorageService;

public class MinioTwoPhaseParticipant implements TwoPhaseParticipant {
    private final FileStorageService storage;
    private final String stagingKey;
    private final String committedKey;
    private final byte[] content;
    private final String contentType;

    private boolean staged;
    private boolean commitAttempted;

    public MinioTwoPhaseParticipant(FileStorageService storage,
                                    String stagingKey,
                                    String committedKey,
                                    byte[] content,
                                    String contentType) {
        this.storage = storage;
        this.stagingKey = stagingKey;
        this.committedKey = committedKey;
        this.content = content;
        this.contentType = contentType;
    }

    @Override
    public String name() {
        return "MinIO";
    }

    @Override
    public void prepare() {
        storage.uploadStaging(stagingKey, content, contentType);
        staged = true;
    }

    @Override
    public void commit() {
        commitAttempted = true;
        storage.promoteToCommitted(stagingKey, committedKey);
        staged = false;
    }

    @Override
    public void rollback() {
        if (commitAttempted) {
            storage.deleteQuietly(committedKey);
            commitAttempted = false;
        }
        if (staged) {
            storage.deleteQuietly(stagingKey);
            staged = false;
        }
    }
}
