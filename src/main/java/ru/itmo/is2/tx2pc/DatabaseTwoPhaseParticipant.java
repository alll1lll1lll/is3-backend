package ru.itmo.is2.tx2pc;

import java.util.function.Supplier;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import jakarta.persistence.EntityManager;

public class DatabaseTwoPhaseParticipant<T> implements TwoPhaseParticipant {
    private final PlatformTransactionManager transactionManager;
    private final EntityManager entityManager;
    private final Supplier<T> work;

    private TransactionStatus status;
    private T result;

    public DatabaseTwoPhaseParticipant(PlatformTransactionManager transactionManager,
                                       EntityManager entityManager,
                                       Supplier<T> work) {
        this.transactionManager = transactionManager;
        this.entityManager = entityManager;
        this.work = work;
    }

    @Override
    public String name() {
        return "PostgreSQL";
    }

    @Override
    public void prepare() {
        DefaultTransactionDefinition definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        definition.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
        definition.setName("import-2pc-db");
        status = transactionManager.getTransaction(definition);
        result = work.get();
        entityManager.flush();
    }

    @Override
    public void commit() {
        if (status != null && !status.isCompleted()) {
            transactionManager.commit(status);
        }
    }

    @Override
    public void rollback() {
        if (status != null && !status.isCompleted()) {
            transactionManager.rollback(status);
        }
    }

    public T getResult() {
        return result;
    }
}
