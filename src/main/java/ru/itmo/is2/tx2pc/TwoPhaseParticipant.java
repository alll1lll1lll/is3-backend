package ru.itmo.is2.tx2pc;

public interface TwoPhaseParticipant {
    String name();

    void prepare();

    void commit();

    void rollback();
}
