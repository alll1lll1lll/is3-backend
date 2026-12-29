package ru.itmo.is2.tx2pc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class TwoPhaseCoordinator {

    public void execute(String txId,
                        TwoPhaseParticipant storageParticipant,
                        TwoPhaseParticipant databaseParticipant,
                        FaultPoint faultPoint) {
        FaultPoint fault = faultPoint == null ? FaultPoint.NONE : faultPoint;
        List<TwoPhaseParticipant> active = new ArrayList<>(2);

        logPhase("2PC Phase 1: PREPARE started", "2pc_prepare_start", txId);
        try {
            prepareParticipant(txId, active, storageParticipant);
            triggerFaultIfMatched(fault, FaultPoint.AFTER_STORAGE_PREPARE,
                    "Simulated business logic RuntimeException between MinIO prepare and DB prepare");
            prepareParticipant(txId, active, databaseParticipant);
            triggerFaultIfMatched(fault, FaultPoint.AFTER_DB_PREPARE,
                    "Simulated business logic RuntimeException after Phase 1 prepare before Phase 2 commit");
        } catch (RuntimeException ex) {
            abortTransaction(txId, "2PC Phase 1 ABORTED", "2pc_prepare_aborted", active, ex);
            throw ex;
        }

        logPhase("2PC Phase 2: COMMIT started", "2pc_commit_start", txId);
        try {
            commitParticipant(txId, storageParticipant);
            triggerFaultIfMatched(fault, FaultPoint.AFTER_STORAGE_COMMIT,
                    "Simulated business logic RuntimeException between MinIO commit and DB commit");
            commitParticipant(txId, databaseParticipant);
            logPhase("2PC transaction COMMITTED", "2pc_committed", txId);
        } catch (RuntimeException ex) {
            abortTransaction(txId, "2PC Phase 2 FAILED", "2pc_commit_aborted", active, ex);
            throw ex;
        }
    }

    private void prepareParticipant(String txId, List<TwoPhaseParticipant> active, TwoPhaseParticipant participant) {
        active.add(participant);
        participant.prepare();
        log.atInfo()
                .setMessage("2PC participant voted PREPARED")
                .addKeyValue("event", "2pc_participant_prepared")
                .addKeyValue("txId", txId)
                .addKeyValue("participant", participant.name())
                .log();
    }

    private void commitParticipant(String txId, TwoPhaseParticipant participant) {
        participant.commit();
        log.atInfo()
                .setMessage("2PC participant COMMITTED")
                .addKeyValue("event", "2pc_participant_committed")
                .addKeyValue("txId", txId)
                .addKeyValue("participant", participant.name())
                .log();
    }

    private void abortTransaction(String txId, String message, String event,
                                  List<TwoPhaseParticipant> active, RuntimeException cause) {
        log.atWarn()
                .setMessage(message)
                .addKeyValue("event", event)
                .addKeyValue("txId", txId)
                .addKeyValue("reason", cause.getMessage())
                .log();
        List<TwoPhaseParticipant> reversed = new ArrayList<>(active);
        Collections.reverse(reversed);
        for (TwoPhaseParticipant participant : reversed) {
            try {
                participant.rollback();
                log.atInfo()
                        .setMessage("2PC participant ROLLED BACK")
                        .addKeyValue("event", "2pc_participant_rolled_back")
                        .addKeyValue("txId", txId)
                        .addKeyValue("participant", participant.name())
                        .log();
            } catch (RuntimeException rollbackEx) {
                log.atError()
                        .setMessage("2PC rollback error")
                        .setCause(rollbackEx)
                        .addKeyValue("event", "2pc_rollback_error")
                        .addKeyValue("txId", txId)
                        .addKeyValue("participant", participant.name())
                        .log();
            }
        }
    }

    private static void triggerFaultIfMatched(FaultPoint actual, FaultPoint expected, String message) {
        if (actual == expected) {
            throw new IllegalStateException(message);
        }
    }

    private static void logPhase(String message, String event, String txId) {
        log.atInfo()
                .setMessage(message)
                .addKeyValue("event", event)
                .addKeyValue("txId", txId)
                .log();
    }
}
