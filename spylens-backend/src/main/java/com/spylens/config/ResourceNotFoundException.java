package com.spylens.config;

/** Ressource demandée absente : renvoyée en 404 par {@link GlobalExceptionHandler}. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
