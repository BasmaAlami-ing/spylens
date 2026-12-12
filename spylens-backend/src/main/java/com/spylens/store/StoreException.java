package com.spylens.store;

import org.springframework.http.HttpStatus;

/** Erreur métier sur les boutiques, avec le code HTTP à renvoyer. */
public class StoreException extends RuntimeException {

    private final HttpStatus status;

    public StoreException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
