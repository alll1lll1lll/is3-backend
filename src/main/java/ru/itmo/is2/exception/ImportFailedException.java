package ru.itmo.is2.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import lombok.Getter;

@Getter
public class ImportFailedException extends ApiException {
    private final Map<String, String> errors;
    private final Integer operationId;

    public ImportFailedException(String message, Map<String, String> errors) {
        this(message, errors, null);
    }

    private ImportFailedException(String message, Map<String, String> errors, Integer operationId) {
        super(ErrorCode.IMPORT_FAILED, message);
        this.errors = new LinkedHashMap<>(errors);
        this.operationId = operationId;
    }

    public static ImportFailedException of(String message) {
        return new ImportFailedException(message, Map.of());
    }

    public static ImportFailedException record(int number, String problem) {
        return new ImportFailedException("Record " + number + " cannot be imported",
                Map.of(recordKey(number, null), problem));
    }

    public static String recordKey(int number, String field) {
        return field == null || field.isEmpty() ? "record " + number : "record " + number + "." + field;
    }

    public ImportFailedException forOperation(Integer id) {
        return new ImportFailedException("Import #" + id + " failed: " + getMessage(), errors, id);
    }

    public String describe() {
        if (errors.isEmpty()) {
            return getMessage();
        }
        return getMessage() + ": " + errors.entrySet().stream()
                .map(entry -> entry.getKey() + ": " + entry.getValue())
                .collect(Collectors.joining("; "));
    }
}
