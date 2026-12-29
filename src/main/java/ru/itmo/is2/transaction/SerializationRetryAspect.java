package ru.itmo.is2.transaction;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.extern.slf4j.Slf4j;
import ru.itmo.is2.exception.TransactionConflictException;

@Slf4j
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SerializationRetryAspect {
    private final int maxAttempts;

    public SerializationRetryAspect(@Value("${app.transaction.max-attempts:10}") int maxAttempts) {
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    @Around("@annotation(ru.itmo.is2.transaction.SerializableTransaction)")
    public Object retry(ProceedingJoinPoint call) throws Throwable {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return call.proceed();
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return call.proceed();
            } catch (RuntimeException e) {
                if (!SerializationFailures.isSerializationFailure(e)) {
                    throw e;
                }
                log.atInfo()
                        .setMessage("Serialization failure")
                        .addKeyValue("event", "serialization_failure")
                        .addKeyValue("method", call.getSignature().toShortString())
                        .addKeyValue("attempt", attempt)
                        .log();
                if (attempt >= maxAttempts) {
                    throw new TransactionConflictException();
                }
                SerializationFailures.pauseBeforeRetry(attempt);
            }
        }
    }
}
