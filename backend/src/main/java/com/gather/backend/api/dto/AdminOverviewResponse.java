package com.gather.backend.api.dto;

public record AdminOverviewResponse(
        long customers,
        long restaurants,
        long partners,
        long orders) {
}
