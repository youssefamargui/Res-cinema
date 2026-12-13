package com.cineresa.reservations.remote;

/**
 * Erreur renvoyee par un service distant, conservee telle quelle
 * (statut HTTP et code metier) pour la restituer au client appele.
 */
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
