package com.gather.backend.api.dto;

public record LocationPointResponse(
        double latitude,
        double longitude,
        String recordedAt) {
}
