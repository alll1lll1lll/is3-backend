package ru.itmo.is2.exception;

public class StorageException extends ApiException {
    public StorageException(String message) {
        super(ErrorCode.STORAGE_UNAVAILABLE, message);
    }

    public StorageException(String message, Throwable cause) {
        super(ErrorCode.STORAGE_UNAVAILABLE, message, cause);
    }
}
