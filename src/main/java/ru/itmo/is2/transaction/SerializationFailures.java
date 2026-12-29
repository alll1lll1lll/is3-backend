package ru.itmo.is2.transaction;

import java.sql.SQLException;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.eclipse.persistence.exceptions.EclipseLinkException;

import ru.itmo.is2.exception.TransactionConflictException;

public final class SerializationFailures {
    private static final Set<String> RETRYABLE_STATES = Set.of("40001", "40P01");
    private static final long BASE_PAUSE_MS = 10;
    private static final long MAX_PAUSE_MS = 500;

    private SerializationFailures() {
    }

    public static boolean isSerializationFailure(Throwable error) {
        int depth = 0;
        for (Throwable current = error; current != null && depth < 32; depth++) {
            if (current instanceof SQLException sql && RETRYABLE_STATES.contains(sql.getSQLState())) {
                return true;
            }
            Throwable next = current.getCause();
            if (next == null && current instanceof EclipseLinkException eclipseLink) {
                next = eclipseLink.getInternalException();
            }
            current = next == current ? null : next;
        }
        return false;
    }

    public static void pauseBeforeRetry(int attempt) {
        long limit = Math.min(MAX_PAUSE_MS, BASE_PAUSE_MS << Math.min(attempt, 10));
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(limit / 2, limit + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransactionConflictException();
        }
    }
}
