package com.cineresa.reservations.remote;

import java.util.function.Predicate;

import feign.RetryableException;

public class RetryableRemoteExceptionPredicate implements Predicate<Throwable> {

    @Override
    public boolean test(Throwable throwable) {
        return throwable instanceof RetryableException
                || throwable instanceof RemoteServiceException remote && remote.getStatus() >= 500;
    }
}
