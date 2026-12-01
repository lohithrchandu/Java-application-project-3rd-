package com.gather.backend.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "application_state")
public class PersistentStateEntity {
    @Id
    private String id;

    @Column(nullable = false, length = 10000000)
    private String payload;

    protected PersistentStateEntity() {
    }

    public PersistentStateEntity(String id, String payload) {
        this.id = id;
        this.payload = payload;
    }

    public String getId() {
        return id;
    }

    public String getPayload() {
        return payload;
    }
}
