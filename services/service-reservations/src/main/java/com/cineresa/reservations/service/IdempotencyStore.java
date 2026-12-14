package com.cineresa.reservations.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.reservations.domain.IdempotencyRecord;
import com.cineresa.reservations.repository.IdempotencyRecordRepository;

@Service
public class IdempotencyStore {

    private final IdempotencyRecordRepository repository;

    public IdempotencyStore(IdempotencyRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Claim claim(String key, String requestHash) {
        Optional<IdempotencyRecord> existing = repository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return new Claim(existing.get(), false);
        }
        IdempotencyRecord record = repository.saveAndFlush(new IdempotencyRecord(key, requestHash));
        return new Claim(record, true);
    }

    @Transactional(readOnly = true)
    public Optional<IdempotencyRecord> find(String key) {
        return repository.findByIdempotencyKey(key);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(String key, int status, String responseBody) {
        IdempotencyRecord record = repository.findByIdempotencyKey(key)
                .orElseThrow(() -> new IllegalStateException("idempotency claim disappeared: " + key));
        record.complete(status, responseBody);
        repository.save(record);
    }

    public record Claim(IdempotencyRecord record, boolean owner) {
    }
}
