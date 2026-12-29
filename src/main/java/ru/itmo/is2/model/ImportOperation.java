package ru.itmo.is2.model;

import java.util.Date;

import org.eclipse.persistence.annotations.JoinFetch;
import org.eclipse.persistence.annotations.JoinFetchType;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Cacheable(true)
@Table(name = "is2_import_operation")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ImportOperation {
    public static final int MAX_ERROR_LENGTH = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinFetch(JoinFetchType.OUTER)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ImportStatus status;

    @Column(name = "file_name", nullable = false, updatable = false)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, updatable = false, length = 10)
    private ImportFormat format;

    @Column(name = "objects_count")
    private Integer objectsCount;

    @Column(name = "error_message", length = MAX_ERROR_LENGTH)
    private String errorMessage;

    @Column(name = "storage_object_key", length = 512)
    private String storageObjectKey;

    @Column(name = "content_type", length = 128)
    private String contentType;

    @Column(name = "file_size")
    private Long fileSize;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "started_at", nullable = false, updatable = false)
    private Date startedAt;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "finished_at")
    private Date finishedAt;

    public ImportOperation(AppUser user, String fileName, ImportFormat format) {
        this.user = user;
        this.fileName = fileName;
        this.format = format;
        this.status = ImportStatus.IN_PROGRESS;
        this.startedAt = new Date();
    }

    public void succeed(int count, String storageObjectKey, String contentType, long fileSize) {
        status = ImportStatus.SUCCESS;
        objectsCount = count;
        this.storageObjectKey = storageObjectKey;
        this.contentType = contentType;
        this.fileSize = fileSize;
        errorMessage = null;
        finishedAt = new Date();
    }

    public void fail(String message) {
        status = ImportStatus.FAILED;
        objectsCount = null;
        storageObjectKey = null;
        contentType = null;
        fileSize = null;
        errorMessage = message == null || message.length() <= MAX_ERROR_LENGTH
                ? message
                : message.substring(0, MAX_ERROR_LENGTH - 3) + "...";
        finishedAt = new Date();
    }
}
