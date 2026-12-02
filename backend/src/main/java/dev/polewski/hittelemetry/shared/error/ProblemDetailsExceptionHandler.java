package dev.polewski.hittelemetry.shared.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** RFC 9457 responses for domain errors; framework errors are handled by the superclass. */
@RestControllerAdvice
class ProblemDetailsExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomainException(DomainException exception) {
        var problem = switch (exception) {
            case ResourceNotFoundException e -> ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
            case InvalidStateException e -> ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        };
        problem.setTitle(switch (exception) {
            case ResourceNotFoundException _ -> "Resource not found";
            case InvalidStateException _ -> "Invalid state";
        });
        return problem;
    }
}
