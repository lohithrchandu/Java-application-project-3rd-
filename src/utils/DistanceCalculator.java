package utils;

import java.util.Objects;
import models.Location;

/**
 * Provides distance calculations for locations in the food delivery system.
 */
public final class DistanceCalculator {

    private DistanceCalculator() {
    }

    /**
     * Calculates the straight-line Euclidean distance between two locations.
     *
     * @param a the first location
     * @param b the second location
     * @return the Euclidean distance between the locations
     * @throws NullPointerException if either location is {@code null}
     */
    public static double distance(Location a, Location b) {
        Objects.requireNonNull(a, "a cannot be null");
        Objects.requireNonNull(b, "b cannot be null");

        double deltaX = b.getX() - a.getX();
        double deltaY = b.getY() - a.getY();
        return Math.sqrt((deltaX * deltaX) + (deltaY * deltaY));
    }
}
