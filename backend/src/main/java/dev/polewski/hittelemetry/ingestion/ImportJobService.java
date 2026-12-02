package dev.polewski.hittelemetry.ingestion;

import dev.polewski.hittelemetry.shared.error.ResourceNotFoundException;
import dev.polewski.hittelemetry.shared.security.CurrentUser;
import io.awspring.cloud.s3.S3Template;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ImportJobService {

    static final String CSV_CONTENT_TYPE = "text/csv";

    private final ImportJobRepository repository;
    private final S3Template s3Template;
    private final IngestionProperties properties;
    private final Clock clock;

    ImportJobService(ImportJobRepository repository, S3Template s3Template, IngestionProperties properties,
            Clock clock) {
        this.repository = repository;
        this.s3Template = s3Template;
        this.properties = properties;
        this.clock = clock;
    }

    /** Registers a PENDING job and signs a PUT URL for its object key {@code <prefix><userId>/<jobId>.csv}. */
    @Transactional
    CreateImportResponse createImport(CurrentUser user, String originalFilename) {
        var jobId = UUID.randomUUID();
        var s3Key = "%s%s/%s.csv".formatted(properties.keyPrefix(), user.id(), jobId);
        var now = clock.instant();
        var job = repository.save(ImportJob.create(jobId, user.id(), s3Key, originalFilename, now));

        var uploadUrl = s3Template.createSignedPutURL(
                properties.bucket(), s3Key, properties.uploadUrlTtl(), null, CSV_CONTENT_TYPE);
        try {
            return new CreateImportResponse(ImportJobResponse.from(job), uploadUrl.toURI(), "PUT",
                    Map.of(HttpHeaders.CONTENT_TYPE, CSV_CONTENT_TYPE), now.plus(properties.uploadUrlTtl()));
        } catch (URISyntaxException e) {
            throw new IllegalStateException("S3 returned an invalid pre-signed URL", e);
        }
    }

    @Transactional(readOnly = true)
    ImportJobResponse get(CurrentUser user, UUID jobId) {
        return repository.findByIdAndUserId(jobId, user.id())
                .map(ImportJobResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Import job", jobId));
    }

    @Transactional(readOnly = true)
    List<ImportJobResponse> listRecent(CurrentUser user) {
        return repository.findTop50ByUserIdOrderByCreatedAtDesc(user.id()).stream()
                .map(ImportJobResponse::from)
                .toList();
    }
}
