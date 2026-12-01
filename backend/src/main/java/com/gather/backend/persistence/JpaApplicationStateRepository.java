package com.gather.backend.persistence;

import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import repositories.ApplicationStateRepository;

@Component
public class JpaApplicationStateRepository
        implements ApplicationStateRepository {
    private static final String STATE_ID = "main";

    private final PersistentStateRepository repository;

    public JpaApplicationStateRepository(
            PersistentStateRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> load() {
        return repository.findById(STATE_ID)
                .map(PersistentStateEntity::getPayload);
    }

    @Override
    @Transactional
    public void save(String serializedState) {
        repository.save(new PersistentStateEntity(
                STATE_ID, serializedState));
    }
}
