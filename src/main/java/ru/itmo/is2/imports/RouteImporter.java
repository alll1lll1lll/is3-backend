package ru.itmo.is2.imports;

import static ru.itmo.is2.event.ChangeEvent.Action.CREATED;
import static ru.itmo.is2.event.ChangeEvent.EntityType.COORDINATES;
import static ru.itmo.is2.event.ChangeEvent.EntityType.LOCATION;
import static ru.itmo.is2.event.ChangeEvent.EntityType.ROUTE;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import ru.itmo.is2.dto.imports.ImportOperationDto;
import ru.itmo.is2.dto.imports.ImportRecord;
import ru.itmo.is2.event.ChangeNotifier;
import ru.itmo.is2.exception.ApiException;
import ru.itmo.is2.exception.DatabaseConstraintMessages;
import ru.itmo.is2.exception.ImportFailedException;
import ru.itmo.is2.exception.TransactionConflictException;
import ru.itmo.is2.mapper.DtoMapper;
import ru.itmo.is2.service.RouteService;
import ru.itmo.is2.storage.FileStorageService;
import ru.itmo.is2.transaction.SerializationFailures;
import ru.itmo.is2.tx2pc.DatabaseTwoPhaseParticipant;
import ru.itmo.is2.tx2pc.FaultPoint;
import ru.itmo.is2.tx2pc.MinioTwoPhaseParticipant;
import ru.itmo.is2.tx2pc.TwoPhaseCoordinator;

@Slf4j
@Service
public class RouteImporter {
    private final RouteService routeService;
    private final ImportHistoryService history;
    private final ChangeNotifier notifier;
    private final FileStorageService storage;
    private final TwoPhaseCoordinator coordinator;
    private final PlatformTransactionManager transactionManager;
    private final int maxAttempts;

    @PersistenceContext
    private EntityManager entityManager;

    public RouteImporter(RouteService routeService,
                         ImportHistoryService history,
                         ChangeNotifier notifier,
                         FileStorageService storage,
                         TwoPhaseCoordinator coordinator,
                         PlatformTransactionManager transactionManager,
                         @Value("${app.transaction.max-attempts:10}") int maxAttempts) {
        this.routeService = routeService;
        this.history = history;
        this.notifier = notifier;
        this.storage = storage;
        this.coordinator = coordinator;
        this.transactionManager = transactionManager;
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    public ImportOperationDto importAll(Integer operationId,
                                        List<ImportRecord> records,
                                        String fileName,
                                        byte[] fileContent,
                                        String contentType,
                                        FaultPoint faultPoint) {
        String safeFileName = sanitizeForKey(fileName);
        for (int attempt = 1; ; attempt++) {
            String txId = UUID.randomUUID().toString();
            String stagingKey = "pending/" + txId + "/" + safeFileName;
            String committedKey = "committed/op-" + operationId + "/" + txId + "/" + safeFileName;

            MinioTwoPhaseParticipant storageParticipant = new MinioTwoPhaseParticipant(
                    storage, stagingKey, committedKey, fileContent, contentType);
            DatabaseTwoPhaseParticipant<ImportOperationDto> dbParticipant = new DatabaseTwoPhaseParticipant<>(
                    transactionManager,
                    entityManager,
                    () -> persistInDb(operationId, records, committedKey, contentType, fileContent.length));

            try {
                coordinator.execute(txId, storageParticipant, dbParticipant, faultPoint);
                return dbParticipant.getResult();
            } catch (RuntimeException e) {
                if (!SerializationFailures.isSerializationFailure(e)) {
                    throw e;
                }
                log.atInfo()
                        .setMessage("Serialization failure in 2PC import, retrying")
                        .addKeyValue("event", "serialization_failure")
                        .addKeyValue("importId", operationId)
                        .addKeyValue("attempt", attempt)
                        .log();
                if (attempt >= maxAttempts) {
                    throw new TransactionConflictException();
                }
                SerializationFailures.pauseBeforeRetry(attempt);
            }
        }
    }

    private ImportOperationDto persistInDb(Integer operationId,
                                           List<ImportRecord> records,
                                           String committedKey,
                                           String contentType,
                                           long fileSize) {
        notifier.withoutNotifications(() -> {
            for (int i = 0; i < records.size(); i++) {
                create(i + 1, records.get(i));
            }
        });
        ImportOperationDto result = DtoMapper.toDto(
                history.succeed(operationId, records.size(), committedKey, contentType, fileSize));
        notifier.notify(ROUTE, CREATED, null);
        notifier.notify(LOCATION, CREATED, null);
        notifier.notify(COORDINATES, CREATED, null);
        return result;
    }

    private void create(int number, ImportRecord record) {
        try {
            routeService.create(record.toRouteRequest());
        } catch (ApiException e) {
            throw ImportFailedException.record(number, e.getMessage());
        } catch (DataIntegrityViolationException e) {
            throw ImportFailedException.record(number, e.getMostSpecificCause() instanceof SQLException sql
                    ? DatabaseConstraintMessages.describe(sql)
                    : "violates database constraints");
        }
    }

    private static String sanitizeForKey(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "upload";
        }
        return fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
