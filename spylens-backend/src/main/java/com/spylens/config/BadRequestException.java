package com.spylens.config;

/** Requête incohérente : renvoyée en 400 par {@link GlobalExceptionHandler}. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
