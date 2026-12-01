package com.gather.backend.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import repositories.ApplicationStateRepository;
import org.springframework.stereotype.Component;

@Component
public class ApplicationStatePersistence {
    private final ApplicationStateRepository repository;
    private final ObjectMapper objectMapper;

    public ApplicationStatePersistence(
            ApplicationStateRepository repository,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public Optional<ApplicationSnapshot> load() {
        return repository.load().map(this::readSnapshot);
    }

    public void save(ApplicationSnapshot snapshot) {
        try {
            repository.save(objectMapper.writeValueAsString(snapshot));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Could not serialize application state", exception);
        }
    }

    private ApplicationSnapshot readSnapshot(String payload) {
        try {
            return objectMapper.readValue(payload, ApplicationSnapshot.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Could not restore persisted application state", exception);
        }
    }
}
