package dev.polewski.hittelemetry.shared.error;

/** The resource does not exist or is not owned by the current tenant (never disclosed separately). */
public final class ResourceNotFoundException extends DomainException {

    public ResourceNotFoundException(String resource, Object id) {
        super("%s %s not found".formatted(resource, id));
    }
}
