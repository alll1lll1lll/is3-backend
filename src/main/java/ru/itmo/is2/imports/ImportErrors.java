package ru.itmo.is2.imports;

import java.util.LinkedHashMap;
import java.util.Map;

import ru.itmo.is2.exception.ImportFailedException;

class ImportErrors {
    static final int LIMIT = 50;

    private final Map<String, String> errors = new LinkedHashMap<>();
    private int dropped;

    void add(String key, String message) {
        if (errors.containsKey(key)) {
            errors.merge(key, message, (first, second) -> first + "; " + second);
        } else if (errors.size() < LIMIT) {
            errors.put(key, message);
        } else {
            dropped++;
        }
    }

    boolean isEmpty() {
        return errors.isEmpty();
    }

    ImportFailedException toException(String message) {
        Map<String, String> result = new LinkedHashMap<>(errors);
        if (dropped > 0) {
            result.put("more", dropped + " more errors are not shown");
        }
        return new ImportFailedException(message, result);
    }
}
