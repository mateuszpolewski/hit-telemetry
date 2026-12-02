package dev.polewski.hittelemetry.ingestion.csv;

/** The uploaded file can never be imported as-is; retrying will not help. */
public class CsvImportException extends RuntimeException {

    public CsvImportException(String message) {
        super(message);
    }

    public CsvImportException(String message, Throwable cause) {
        super(message, cause);
    }

    static CsvImportException atLine(long line, String message) {
        return new CsvImportException("Line %d: %s".formatted(line, message));
    }
}
