package com.cineresa.payments.remote;

/** Erreur d'un service distant conservee avec son statut et son code metier. */
public class RemoteServiceException extends RuntimeException {

    private final int status;
    private final String code;

    public RemoteServiceException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
