package com.gather.backend.api.dto;

public record PartnerResponse(
        String id,
        String name,
        String category,
        double rating,
        String status) {
}
