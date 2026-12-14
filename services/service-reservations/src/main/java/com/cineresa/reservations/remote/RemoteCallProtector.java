package com.cineresa.reservations.remote;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import feign.RetryableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;

@Component
public class RemoteCallProtector {

    private static final Logger log = LoggerFactory.getLogger(RemoteCallProtector.class);
    private final CircuitBreakerRegistry circuitBreakers;
    private final RetryRegistry retries;
    private final Set<String> observedCircuitBreakers = ConcurrentHashMap.newKeySet();
    private final Set<String> observedRetries = ConcurrentHashMap.newKeySet();

    public RemoteCallProtector(CircuitBreakerRegistry circuitBreakers, RetryRegistry retries) {
        this.circuitBreakers = circuitBreakers;
        this.retries = retries;
    }

    public <T> T executeRead(String dependency, Supplier<T> request) {
        CircuitBreaker circuitBreaker = circuitBreakers.circuitBreaker(dependency);
        Retry retry = retries.retry(dependency);
        if (observedCircuitBreakers.add(dependency)) {
            circuitBreaker.getEventPublisher().onStateTransition(event ->
                    log.warn("CircuitBreaker {}: {}", dependency, event.getStateTransition()));
        }
        if (observedRetries.add(dependency)) {
            retry.getEventPublisher().onRetry(event -> log.warn("Retry {}: {}", dependency, event));
        }

        try {
            return Retry.decorateSupplier(retry,
                    CircuitBreaker.decorateSupplier(circuitBreaker, request)).get();
        } catch (CallNotPermittedException ex) {
            throw unavailable(dependency, ex);
        } catch (RetryableException ex) {
            throw unavailable(dependency, ex);
        }
    }

    /**
     * Appel distant sans valeur de retour (ecriture idempotente : reservation de places,
     * encaissement, remboursement). Soumis au meme Circuit Breaker et au meme Retry.
     */
    public void executeCommand(String dependency, Runnable request) {
        executeRead(dependency, () -> {
            request.run();
            return null;
        });
    }

    private RemoteServiceException unavailable(String dependency, RuntimeException cause) {
        RemoteServiceException failure = new RemoteServiceException(
                503, "DEPENDENCY_UNAVAILABLE", "service distant indisponible : " + dependency);
        failure.addSuppressed(cause);
        return failure;
    }
}
