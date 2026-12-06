package dev.polewski.hittelemetry.ingestion;

import dev.polewski.hittelemetry.ingestion.csv.FileContents;
import dev.polewski.hittelemetry.ingestion.csv.SourceFormat;
import dev.polewski.hittelemetry.shared.error.InvalidStateException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Persistable;

/** Tracks one uploaded CSV from pre-signed URL issuance to completion. State changes go through {@link ImportStatus}. */
@Entity
@Table(name = "import_jobs")
class ImportJob implements Persistable<UUID> {

    static final int MAX_ERROR_MESSAGE_LENGTH = 2000;

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "s3_key", nullable = false, updatable = false)
    private String s3Key;

    @Column(name = "original_filename", nullable = false, updatable = false)
    private String originalFilename;

    @Column(nullable = false)
    private String status;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "inserted_rows", nullable = false)
    private int insertedRows;

    @Column(name = "duplicate_rows", nullable = false)
    private int duplicateRows;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_format")
    private @Nullable SourceFormat sourceFormat;

    @Column(name = "first_session_date")
    private @Nullable LocalDate firstSessionDate;

    @Column(name = "last_session_date")
    private @Nullable LocalDate lastSessionDate;

    @Column(name = "error_message")
    private @Nullable String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private @Nullable Instant completedAt;

    @Transient
    private boolean isNew;

    /** JPA only; fields are populated by Hibernate. */
    @SuppressWarnings("NullAway.Init")
    protected ImportJob() {}

    private ImportJob(UUID id, UUID userId, String s3Key, String originalFilename, Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.s3Key = s3Key;
        this.originalFilename = originalFilename;
        this.status = new ImportStatus.Pending().code();
        this.createdAt = createdAt;
        this.isNew = true;
    }

    static ImportJob create(UUID id, UUID userId, String s3Key, String originalFilename, Instant now) {
        return new ImportJob(id, userId, s3Key, originalFilename, now);
    }

    ImportStatus status() {
        return switch (status) {
            case "PENDING" -> new ImportStatus.Pending();
            case "PROCESSING" -> new ImportStatus.Processing();
            case "COMPLETED" -> new ImportStatus.Completed(totalRows, insertedRows, duplicateRows, contents(),
                    requireCompletedAt());
            case "FAILED" -> new ImportStatus.Failed(errorMessage == null ? "" : errorMessage, requireCompletedAt());
            default -> throw new IllegalStateException("Unknown import status " + status);
        };
    }

    /** Idempotent: a redelivered message may restart a job left PROCESSING by a crashed attempt. */
    void start() {
        switch (status()) {
            case ImportStatus.Pending _, ImportStatus.Processing _ -> status = new ImportStatus.Processing().code();
            case ImportStatus.Completed _, ImportStatus.Failed _ -> throw illegalTransition("start");
        }
    }

    void complete(int totalRows, int insertedRows, int duplicateRows, FileContents contents, Instant now) {
        switch (status()) {
            case ImportStatus.Processing _ -> {
                var completed = new ImportStatus.Completed(totalRows, insertedRows, duplicateRows, contents, now);
                this.status = completed.code();
                this.totalRows = totalRows;
                this.insertedRows = insertedRows;
                this.duplicateRows = duplicateRows;
                this.sourceFormat = contents.format();
                this.firstSessionDate = contents.firstSession();
                this.lastSessionDate = contents.lastSession();
                this.completedAt = now;
            }
            case ImportStatus.Pending _, ImportStatus.Completed _, ImportStatus.Failed _ ->
                    throw illegalTransition("complete");
        }
    }

    void fail(String reason, Instant now) {
        switch (status()) {
            case ImportStatus.Pending _, ImportStatus.Processing _ -> {
                this.status = new ImportStatus.Failed(reason, now).code();
                this.errorMessage = reason.length() > MAX_ERROR_MESSAGE_LENGTH
                        ? reason.substring(0, MAX_ERROR_MESSAGE_LENGTH)
                        : reason;
                this.completedAt = now;
            }
            case ImportStatus.Completed _, ImportStatus.Failed _ -> throw illegalTransition("fail");
        }
    }

    private InvalidStateException illegalTransition(String action) {
        return new InvalidStateException("Cannot %s import job %s in status %s".formatted(action, id, status));
    }

    private @Nullable FileContents contents() {
        return sourceFormat == null ? null : new FileContents(sourceFormat, firstSessionDate, lastSessionDate);
    }

    private Instant requireCompletedAt() {
        if (completedAt == null) {
            throw new IllegalStateException("Terminal import job " + id + " has no completed_at");
        }
        return completedAt;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    UUID userId() {
        return userId;
    }

    String s3Key() {
        return s3Key;
    }

    String originalFilename() {
        return originalFilename;
    }

    Instant createdAt() {
        return createdAt;
    }
}
