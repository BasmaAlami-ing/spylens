package com.spylens.extraction;

/**
 * Levée quand le service Python répond avec une erreur ou est injoignable.
 */
public class ExtractionException extends RuntimeException {

    private final int statusCode;

    public ExtractionException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public ExtractionException(String message, Throwable cause) {
        super(message, cause);
        this.statusCode = 503;
    }

    public int getStatusCode() { return statusCode; }
}
