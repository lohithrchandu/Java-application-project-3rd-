package models;

/**
 * Delivery partner categories and their assumed delivery capabilities.
 *
 * <p>Each category defines the maximum number of simultaneous orders, the
 * maximum delivery range in kilometres from the restaurant, and a typical
 * speed in kilometres per hour. Values are the team's working assumptions.</p>
 */
public enum PartnerCategory {
    BIKE(2, 10.0, 30.0),
    SCOOTER(3, 15.0, 40.0),
    BICYCLE(1, 5.0, 15.0),
    PREMIUM(4, 25.0, 50.0);

    /** Maximum number of orders a partner in this category can carry at once. */
    private final int maxCapacity;
    /** Maximum delivery distance in kilometres from the restaurant. */
    private final double maxRangeKm;
    /** Typical delivery speed in kilometres per hour. */
    private final double speedKmph;

    PartnerCategory(int maxCapacity, double maxRangeKm, double speedKmph) {
        this.maxCapacity = maxCapacity;
        this.maxRangeKm = maxRangeKm;
        this.speedKmph = speedKmph;
    }

    /**
     * Gets the maximum number of simultaneous orders.
     *
     * @return the maximum simultaneous order count
     */
    public int getMaxCapacity() {
        return maxCapacity;
    }

    /**
     * Gets the maximum delivery range from the restaurant in kilometres.
     *
     * @return the maximum range
     */
    public double getMaxRangeKm() {
        return maxRangeKm;
    }

    /**
     * Gets the typical speed in kilometres per hour.
     *
     * @return the speed
     */
    public double getSpeedKmph() {
        return speedKmph;
    }
}
