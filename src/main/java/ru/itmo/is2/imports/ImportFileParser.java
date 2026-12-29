package ru.itmo.is2.imports;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.MappingIterator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.MapperBuilder;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.dataformat.csv.CsvMapper;
import com.fasterxml.jackson.dataformat.csv.CsvParser;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

import ru.itmo.is2.dto.imports.ImportCoordinates;
import ru.itmo.is2.dto.imports.ImportLocation;
import ru.itmo.is2.dto.imports.ImportRecord;
import ru.itmo.is2.exception.ImportFailedException;
import ru.itmo.is2.model.ImportFormat;

@Component
public class ImportFileParser {
    public static final List<String> CSV_COLUMNS = List.of(
            "name", "coordinates.x", "coordinates.y",
            "from.x", "from.y", "from.name",
            "to.x", "to.y", "to.name",
            "distance", "rating");

    private static final char BOM = '﻿';
    private static final Map<Class<?>, String> TYPE_DESCRIPTIONS = Map.of(
            Integer.class, "an integer",
            Long.class, "an integer",
            Float.class, "a number",
            Double.class, "a number",
            String.class, "a string",
            ImportCoordinates.class, "an object with x and y",
            ImportLocation.class, "an object with x, y and name");

    private final ObjectMapper jsonMapper;
    private final ObjectMapper yamlMapper;
    private final CsvMapper csvMapper = new CsvMapper();
    private final int maxRecords;

    public ImportFileParser(@Value("${app.import.max-records}") int maxRecords) {
        this.maxRecords = maxRecords;
        this.jsonMapper = strict(JsonMapper.builder()).build();
        this.yamlMapper = strict(YAMLMapper.builder()).build();
    }

    private static <M extends ObjectMapper, B extends MapperBuilder<M, B>> B strict(B builder) {
        return builder
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS);
    }

    List<ImportRecord> parse(ImportFormat format, InputStream input, ImportErrors errors) throws IOException {
        return switch (format) {
            case JSON -> parseTree(jsonMapper, format, input, errors);
            case YAML -> parseTree(yamlMapper, format, input, errors);
            case CSV -> parseCsv(new String(input.readAllBytes(), StandardCharsets.UTF_8), errors);
        };
    }

    private List<ImportRecord> parseTree(ObjectMapper mapper, ImportFormat format, InputStream input,
                                         ImportErrors errors) throws IOException {
        JsonNode root;
        try {
            root = mapper.readTree(input);
        } catch (JsonProcessingException e) {
            throw ImportFailedException.of("The file is not valid " + format + ": " + syntaxProblem(e));
        }
        if (root == null || root.isMissingNode() || root.isNull()) {
            throw ImportFailedException.of("The file contains no records");
        }
        if (!root.isArray()) {
            throw ImportFailedException.of("The file must contain a list of routes");
        }
        checkSize(root.size());
        List<ImportRecord> records = new ArrayList<>();
        for (int i = 0; i < root.size(); i++) {
            int number = i + 1;
            JsonNode node = root.get(i);
            if (!node.isObject()) {
                errors.add(ImportFailedException.recordKey(number, null), "expected an object with route fields");
                records.add(null);
                continue;
            }
            try {
                records.add(mapper.treeToValue(node, ImportRecord.class));
            } catch (JsonMappingException e) {
                errors.add(ImportFailedException.recordKey(number, path(e)), problem(e));
                records.add(null);
            }
        }
        return records;
    }

    private List<ImportRecord> parseCsv(String content, ImportErrors errors) throws IOException {
        if (!content.isEmpty() && content.charAt(0) == BOM) {
            content = content.substring(1);
        }
        char separator = detectSeparator(content);
        List<List<String>> rows = new ArrayList<>();
        try (MappingIterator<List<String>> iterator = csvMapper.readerForListOf(String.class)
                .with(CsvSchema.emptySchema().withColumnSeparator(separator))
                .with(CsvParser.Feature.WRAP_AS_ARRAY)
                .with(CsvParser.Feature.TRIM_SPACES)
                .readValues(content)) {
            while (iterator.hasNextValue()) {
                List<String> row = iterator.nextValue();
                if (row.stream().anyMatch(cell -> cell != null && !cell.isBlank())) {
                    rows.add(row);
                }
            }
        } catch (RuntimeException | JsonProcessingException e) {
            throw ImportFailedException.of("The file is not valid CSV: " + e.getMessage());
        }
        if (rows.isEmpty()) {
            throw ImportFailedException.of("The file contains no records");
        }
        Map<String, Integer> columns = readHeader(rows.get(0));
        List<List<String>> data = rows.subList(1, rows.size());
        if (data.isEmpty()) {
            throw ImportFailedException.of("The file contains no records");
        }
        checkSize(data.size());
        List<ImportRecord> records = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) {
            records.add(csvRecord(i + 1, data.get(i), columns, separator, errors));
        }
        return records;
    }

    private static char detectSeparator(String content) {
        int end = content.indexOf('\n');
        String header = end < 0 ? content : content.substring(0, end);
        return header.indexOf(';') >= 0 && header.indexOf(',') < 0 ? ';' : ',';
    }

    private static Map<String, Integer> readHeader(List<String> header) {
        Map<String, Integer> columns = new HashMap<>();
        Set<String> unknown = new LinkedHashSet<>();
        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i) == null ? "" : header.get(i).trim().toLowerCase(Locale.ROOT);
            if (!CSV_COLUMNS.contains(name)) {
                unknown.add(name.isEmpty() ? "(empty)" : name);
            } else if (columns.putIfAbsent(name, i) != null) {
                throw ImportFailedException.of("Column '" + name + "' is repeated in the header");
            }
        }
        List<String> missing = CSV_COLUMNS.stream().filter(name -> !columns.containsKey(name)).toList();
        if (!unknown.isEmpty() || !missing.isEmpty()) {
            StringBuilder message = new StringBuilder("The CSV header must contain the columns ")
                    .append(String.join(", ", CSV_COLUMNS));
            if (!missing.isEmpty()) {
                message.append("; missing: ").append(String.join(", ", missing));
            }
            if (!unknown.isEmpty()) {
                message.append("; unknown: ").append(String.join(", ", unknown));
            }
            throw ImportFailedException.of(message.toString());
        }
        return columns;
    }

    private static ImportRecord csvRecord(int number, List<String> row, Map<String, Integer> columns, char separator,
                                          ImportErrors errors) {
        int expected = columns.size();
        if (row.size() != expected) {
            errors.add(ImportFailedException.recordKey(number, null),
                    "expected " + expected + " values, got " + row.size());
            return null;
        }
        CsvRow cells = new CsvRow(number, row, columns, separator, errors);
        ImportRecord record = ImportRecord.builder()
                .name(cells.text("name"))
                .coordinates(cells.allEmpty("coordinates.x", "coordinates.y") ? null
                        : new ImportCoordinates(cells.number("coordinates.x", Long::valueOf),
                                cells.number("coordinates.y", Integer::valueOf)))
                .from(cells.location("from"))
                .to(cells.location("to"))
                .distance(cells.number("distance", Integer::valueOf))
                .rating(cells.number("rating", Float::valueOf))
                .build();
        return cells.failed ? null : record;
    }

    private void checkSize(int size) {
        if (size == 0) {
            throw ImportFailedException.of("The file contains no records");
        }
        if (size > maxRecords) {
            throw ImportFailedException.of("The file contains " + size + " records, the limit is " + maxRecords);
        }
    }

    private static String syntaxProblem(JsonProcessingException e) {
        JsonLocation location = e.getLocation();
        String problem = e.getOriginalMessage();
        return location == null ? problem
                : problem + " (line " + location.getLineNr() + ", column " + location.getColumnNr() + ")";
    }

    private static String path(JsonMappingException e) {
        return e.getPath().stream()
                .map(reference -> reference.getFieldName() != null
                        ? reference.getFieldName()
                        : "[" + reference.getIndex() + "]")
                .collect(Collectors.joining("."));
    }

    private static String problem(JsonMappingException e) {
        if (e instanceof UnrecognizedPropertyException) {
            return "unknown field";
        }
        if (e instanceof InvalidFormatException invalid) {
            return "expected " + describe(invalid.getTargetType());
        }
        if (e instanceof MismatchedInputException mismatched && mismatched.getTargetType() != null) {
            return "expected " + describe(mismatched.getTargetType());
        }
        return "invalid value";
    }

    private static String describe(Class<?> type) {
        return TYPE_DESCRIPTIONS.getOrDefault(type, "a value of type " + type.getSimpleName());
    }

    private static final class CsvRow {
        private final int number;
        private final List<String> row;
        private final Map<String, Integer> columns;
        private final char separator;
        private final ImportErrors errors;
        private boolean failed;

        private CsvRow(int number, List<String> row, Map<String, Integer> columns, char separator,
                       ImportErrors errors) {
            this.number = number;
            this.row = row;
            this.columns = columns;
            this.separator = separator;
            this.errors = errors;
        }

        String text(String column) {
            String value = row.get(columns.get(column));
            return value == null || value.isEmpty() ? null : value;
        }

        boolean allEmpty(String... names) {
            for (String name : names) {
                if (text(name) != null) {
                    return false;
                }
            }
            return true;
        }

        <T extends Number> T number(String column, Function<String, T> parser) {
            String value = text(column);
            if (value == null) {
                return null;
            }
            String normalized = separator == ';' ? value.replace(',', '.') : value;
            try {
                T result = parser.apply(normalized);
                if (Double.isFinite(result.doubleValue())) {
                    return result;
                }
            } catch (NumberFormatException ignored) {
            }
            failed = true;
            errors.add(ImportFailedException.recordKey(number, column), "'" + value + "' is not a valid number");
            return null;
        }

        ImportLocation location(String prefix) {
            String x = prefix + ".x";
            String y = prefix + ".y";
            String name = prefix + ".name";
            if (allEmpty(x, y, name)) {
                return null;
            }
            return new ImportLocation(number(x, Long::valueOf), number(y, Double::valueOf), text(name));
        }
    }
}
