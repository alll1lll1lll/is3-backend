package ru.itmo.is2.imports;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import ru.itmo.is2.dto.common.PageResponse;
import ru.itmo.is2.dto.imports.ImportOperationDto;
import ru.itmo.is2.dto.imports.ImportRecord;
import ru.itmo.is2.exception.ApiException;
import ru.itmo.is2.exception.BadRequestException;
import ru.itmo.is2.exception.ImportFailedException;
import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.ImportFormat;
import ru.itmo.is2.model.ImportOperation;
import ru.itmo.is2.model.ImportStatus;
import ru.itmo.is2.security.user.CurrentUserService;
import ru.itmo.is2.storage.FileStorageService;
import ru.itmo.is2.tx2pc.FaultPoint;

@Slf4j
@Service
public class ImportService {
    private static final int MAX_FILE_NAME_LENGTH = 255;

    private final ImportFileParser parser;
    private final Validator validator;
    private final ImportHistoryService history;
    private final RouteImporter importer;
    private final CurrentUserService currentUser;
    private final FileStorageService storage;
    private final boolean faultInjectionEnabled;

    public ImportService(ImportFileParser parser,
                         Validator validator,
                         ImportHistoryService history,
                         RouteImporter importer,
                         CurrentUserService currentUser,
                         FileStorageService storage,
                         @Value("${app.import.fault-injection-enabled:true}") boolean faultInjectionEnabled) {
        this.parser = parser;
        this.validator = validator;
        this.history = history;
        this.importer = importer;
        this.currentUser = currentUser;
        this.storage = storage;
        this.faultInjectionEnabled = faultInjectionEnabled;
    }

    public record DownloadedImportFile(String fileName, String contentType, byte[] content) {
    }

    public ImportOperationDto importFile(MultipartFile file) {
        return importFile(file, FaultPoint.NONE);
    }

    public ImportOperationDto importFile(MultipartFile file, FaultPoint requestedFault) {
        String fileName = fileName(file);
        ImportFormat format = ImportFormat.fromFileName(fileName).orElseThrow(() ->
                new BadRequestException("Unsupported file type: upload a .json, .yaml, .yml or .csv file"));
        if (file.isEmpty()) {
            throw new BadRequestException("The file is empty");
        }
        FaultPoint effectiveFault = faultInjectionEnabled && requestedFault != null
                ? requestedFault
                : FaultPoint.NONE;

        byte[] content = readBytes(file);
        String contentType = resolveContentType(file, format);

        AppUser user = currentUser.get();
        Integer operationId = history.start(user, fileName, format);
        try {
            List<ImportRecord> records = readRecords(format, content);
            ImportOperationDto result = importer.importAll(
                    operationId, records, fileName, content, contentType, effectiveFault);
            log.atInfo()
                    .setMessage("Import finished")
                    .addKeyValue("event", "import_succeeded")
                    .addKeyValue("importId", operationId)
                    .addKeyValue("objects", result.getObjectsCount())
                    .addKeyValue("storageKey", result.getStorageObjectKey())
                    .log();
            return result;
        } catch (ImportFailedException e) {
            markFailed(operationId, e.describe());
            throw e.forOperation(operationId);
        } catch (ApiException e) {
            markFailed(operationId, e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            String message = e.getMessage() != null && !e.getMessage().isBlank()
                    ? e.getClass().getSimpleName() + ": " + e.getMessage()
                    : "Unexpected server error: " + e.getClass().getSimpleName();
            markFailed(operationId, message);
            throw e;
        }
    }

    public PageResponse<ImportOperationDto> findPage(int page, int size) {
        return history.findPage(page, size);
    }

    public DownloadedImportFile downloadFile(Integer operationId) {
        ImportOperation operation = history.getAuthorizedOperation(operationId);
        if (operation.getStatus() != ImportStatus.SUCCESS
                || operation.getStorageObjectKey() == null
                || operation.getStorageObjectKey().isBlank()) {
            throw ResourceNotFoundException.importFile(operationId);
        }
        FileStorageService.StoredFile stored = storage.download(operation.getStorageObjectKey());
        String contentType = operation.getContentType() != null && !operation.getContentType().isBlank()
                ? operation.getContentType()
                : stored.contentType();
        return new DownloadedImportFile(operation.getFileName(), contentType, stored.content());
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw ImportFailedException.of("The file cannot be read");
        }
    }

    private List<ImportRecord> readRecords(ImportFormat format, byte[] content) {
        ImportErrors errors = new ImportErrors();
        List<ImportRecord> records;
        try (InputStream input = new ByteArrayInputStream(content)) {
            records = parser.parse(format, input, errors);
        } catch (IOException e) {
            throw ImportFailedException.of("The file cannot be read");
        }
        for (int i = 0; i < records.size(); i++) {
            ImportRecord record = records.get(i);
            if (record == null) {
                continue;
            }
            int number = i + 1;
            validator.validate(record).forEach(violation -> errors.add(
                    ImportFailedException.recordKey(number, violation.getPropertyPath().toString()),
                    violation.getMessage()));
        }
        if (!errors.isEmpty()) {
            throw errors.toException("The file contains invalid records, nothing was imported");
        }
        return records;
    }

    private void markFailed(Integer operationId, String reason) {
        try {
            history.fail(operationId, reason);
        } catch (RuntimeException historyEx) {
            log.atWarn()
                    .setMessage("Unable to record FAILED status in import history (database may be unavailable)")
                    .addKeyValue("importId", operationId)
                    .addKeyValue("reason", historyEx.getMessage())
                    .log();
        }
        log.atInfo()
                .setMessage("Import failed")
                .addKeyValue("event", "import_failed")
                .addKeyValue("importId", operationId)
                .addKeyValue("reason", reason)
                .log();
    }

    private static String resolveContentType(MultipartFile file, ImportFormat format) {
        String provided = file.getContentType();
        if (provided != null && !provided.isBlank() && !"application/octet-stream".equalsIgnoreCase(provided)) {
            return provided;
        }
        return switch (format) {
            case JSON -> "application/json";
            case YAML -> "application/x-yaml";
            case CSV -> "text/csv";
        };
    }

    private static String fileName(MultipartFile file) {
        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            return "upload";
        }
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1).trim();
        return name.length() <= MAX_FILE_NAME_LENGTH ? name : name.substring(name.length() - MAX_FILE_NAME_LENGTH);
    }
}
