package dev.polewski.hittelemetry.ingestion;

import dev.polewski.hittelemetry.shared.security.CurrentUserProvider;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/imports")
class ImportController {

    private final ImportJobService importJobService;
    private final CurrentUserProvider currentUser;

    ImportController(ImportJobService importJobService, CurrentUserProvider currentUser) {
        this.importJobService = importJobService;
        this.currentUser = currentUser;
    }

    @PostMapping
    ResponseEntity<CreateImportResponse> create(@Valid @RequestBody CreateImportRequest request) {
        var created = importJobService.createImport(currentUser.get(), request.filename());
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.job().id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    List<ImportJobResponse> list() {
        return importJobService.listRecent(currentUser.get());
    }

    @GetMapping("/{id}")
    ImportJobResponse get(@PathVariable UUID id) {
        return importJobService.get(currentUser.get(), id);
    }
}
