package com.gather.backend.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PersistentStateRepository
        extends JpaRepository<PersistentStateEntity, String> {
}
