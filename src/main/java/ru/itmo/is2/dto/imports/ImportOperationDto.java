package ru.itmo.is2.dto.imports;

import java.util.Date;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.itmo.is2.model.ImportFormat;
import ru.itmo.is2.model.ImportStatus;

@Getter
@AllArgsConstructor
public class ImportOperationDto {
    private Integer id;
    private ImportStatus status;
    private String username;
    private Integer objectsCount;
    private String fileName;
    private ImportFormat format;
    private Date startedAt;
    private Date finishedAt;
    private String errorMessage;
    private String storageObjectKey;
    private Long fileSize;
    private boolean fileAvailable;
}
