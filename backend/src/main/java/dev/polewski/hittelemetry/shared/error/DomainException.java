package dev.polewski.hittelemetry.shared.error;

/** Closed hierarchy of business errors; each subtype maps to exactly one HTTP status. */
public abstract sealed class DomainException extends RuntimeException
        permits ResourceNotFoundException, InvalidStateException {

    protected DomainException(String message) {
        super(message);
    }
}
