package com.cineresa.reservations.service;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cineresa.reservations.domain.IdempotencyRecord;
import com.cineresa.reservations.exception.BusinessRuleException;
import com.cineresa.reservations.exception.ErrorResponse;
import com.cineresa.reservations.exception.ResourceNotFoundException;
import com.cineresa.reservations.remote.RemoteServiceException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class IdempotencyService {

    private final IdempotencyStore store;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyStore store, ObjectMapper objectMapper) {
        this.store = store;
        this.objectMapper = objectMapper;
    }

    public <T> CachedResponse<T> execute(String key, Object request, String path, Class<T> responseType,
                                         Function<T, URI> location, Supplier<T> operation) {
        validateKey(key);
        String requestHash = hash(request);
        IdempotencyStore.Claim claim;
        try {
            claim = store.claim(key, requestHash);
        } catch (DataIntegrityViolationException concurrentClaim) {
            IdempotencyRecord concurrentRecord = store.find(key)
                    .orElseThrow(() -> concurrentClaim);
            return replayOrReject(concurrentRecord, requestHash, responseType, location);
        }

        if (!claim.owner()) {
            return replayOrReject(claim.record(), requestHash, responseType, location);
        }

        T response;
        try {
            response = operation.get();
        } catch (BusinessRuleException ex) {
            return cacheError(key, ex.getStatus(), ex.getCode(), ex.getMessage(), path);
        } catch (ResourceNotFoundException ex) {
            return cacheError(key, 404, ex.getCode(), ex.getMessage(), path);
        } catch (RemoteServiceException ex) {
            int status = ex.getStatus() >= 500 ? 503 : ex.getStatus();
            return cacheError(key, status, ex.getCode(), ex.getMessage(), path);
        }
        try {
            store.complete(key, 201, objectMapper.writeValueAsString(response));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("cannot persist idempotent response", ex);
        }
        return new CachedResponse<>(201, response, location.apply(response), null);
    }

    private <T> CachedResponse<T> replayOrReject(IdempotencyRecord record, String requestHash,
                                                  Class<T> responseType, Function<T, URI> location) {
        if (!record.getRequestHash().equals(requestHash)) {
            throw new BusinessRuleException("IDEMPOTENCY_KEY_REUSED",
                    "la cle d'idempotence a deja ete utilisee avec un corps different", 409);
        }
        if (record.getResponseStatus() == 0 || record.getResponseBody() == null) {
            throw new BusinessRuleException("IDEMPOTENCY_REQUEST_IN_PROGRESS",
                    "une requete avec cette cle est deja en cours ou doit etre verifiee", 409);
        }
        try {
            if (record.getResponseStatus() >= 400) {
                ErrorResponse response = objectMapper.readValue(record.getResponseBody(), ErrorResponse.class);
                return new CachedResponse<>(record.getResponseStatus(), null, null, response);
            }
            T response = objectMapper.readValue(record.getResponseBody(), responseType);
            return new CachedResponse<>(record.getResponseStatus(), response, location.apply(response), null);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("cannot read persisted idempotent response", ex);
        }
    }

    private <T> CachedResponse<T> cacheError(String key, int status, String code, String message, String path) {
        HttpStatus httpStatus = HttpStatus.resolve(status);
        if (httpStatus == null) {
            httpStatus = HttpStatus.BAD_GATEWAY;
        }
        ErrorResponse response = new ErrorResponse(LocalDateTime.now(), httpStatus.value(), httpStatus.name(),
                code, message, path);
        try {
            store.complete(key, httpStatus.value(), objectMapper.writeValueAsString(response));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("cannot persist idempotent error response", ex);
        }
        return new CachedResponse<>(httpStatus.value(), null, null, response);
    }

    private void validateKey(String key) {
        try {
            UUID.fromString(key);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleException("INVALID_IDEMPOTENCY_KEY",
                    "l'en-tete Idempotency-Key doit contenir un UUID valide", 400);
        }
        if (key.length() > 100) {
            throw new BusinessRuleException("INVALID_IDEMPOTENCY_KEY",
                    "l'en-tete Idempotency-Key depasse la longueur autorisee", 400);
        }
    }

    private String hash(Object request) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(request);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(body);
            return HexFormat.of().formatHex(digest);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("cannot fingerprint request body", ex);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public record CachedResponse<T>(int status, T body, URI location, ErrorResponse errorBody) {
    }
}
