package com.gather.backend.api.dto;

import java.util.List;

public record TrackingResponse(
        String orderNumber,
        String partnerName,
        LocationPointResponse currentLocation,
        List<LocationPointResponse> path,
        Double destinationLatitude,
        Double destinationLongitude) {
}
