package ru.itmo.is2.tx2pc;

public enum FaultPoint {
    NONE,
    AFTER_STORAGE_PREPARE,
    AFTER_DB_PREPARE,
    AFTER_STORAGE_COMMIT
}
