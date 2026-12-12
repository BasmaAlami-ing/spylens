package com.spylens.forecast;

/** Service Python de prévision indisponible : renvoyée en 503. */
public class MlServiceException extends RuntimeException {
    public MlServiceException(String detail) {
        super("Service de prévision indisponible : " + detail);
    }
}
