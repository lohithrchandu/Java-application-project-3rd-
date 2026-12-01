package com.gather.backend.config;

import models.Location;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LocationProjection {
    private static final double KM_PER_DEGREE_LATITUDE = 110.574;
    private static final double KM_PER_DEGREE_LONGITUDE_AT_EQUATOR = 111.320;

    private final double originLatitude;
    private final double originLongitude;

    public LocationProjection(
            @Value("${app.location.origin-latitude}") double originLatitude,
            @Value("${app.location.origin-longitude}") double originLongitude) {
        this.originLatitude = originLatitude;
        this.originLongitude = originLongitude;
    }

    public Location toLocalPlane(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude)
                || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException(
                    "Location coordinates are outside valid GPS ranges");
        }
        double x = (longitude - originLongitude)
                * KM_PER_DEGREE_LONGITUDE_AT_EQUATOR
                * Math.cos(Math.toRadians(originLatitude));
        double y = (latitude - originLatitude)
                * KM_PER_DEGREE_LATITUDE;
        return new Location(x, y);
    }
}
