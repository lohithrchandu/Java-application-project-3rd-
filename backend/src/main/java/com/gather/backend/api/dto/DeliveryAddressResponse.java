package com.gather.backend.api.dto;

public record DeliveryAddressResponse(
        String label,
        String addressLine,
        String city,
        String postalCode,
        double latitude,
        double longitude) {
}
