package dev.polewski.hittelemetry.shared.error;

/** An operation is not allowed in the aggregate's current state. */
public final class InvalidStateException extends DomainException {

    public InvalidStateException(String message) {
        super(message);
    }
}
