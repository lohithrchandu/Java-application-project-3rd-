package models;

/**
 * Represents a point in the delivery application's coordinate system.
 */
public class Location {
    private final double x;
    private final double y;

    /**
     * Creates a location.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @throws IllegalArgumentException if either coordinate is not finite
     */
    public Location(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("coordinates must be finite");
        }
        this.x = x;
        this.y = y;
    }

    /**
     * Gets the x coordinate.
     *
     * @return the x coordinate
     */
    public double getX() {
        return x;
    }

    /**
     * Gets the y coordinate.
     *
     * @return the y coordinate
     */
    public double getY() {
        return y;
    }
}
