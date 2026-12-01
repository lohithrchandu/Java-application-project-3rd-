package fees;

import java.time.LocalDateTime;
import models.Order;

/**
 * Calculates a delivery fee based on distance.
 */
public class DistanceBasedFee implements DeliveryFeeStrategy {

    private final double baseFee = 20.0;
    private final double ratePerKm = 5.0;

    /**
     * Creates a distance-based fee strategy.
     */
    public DistanceBasedFee() {
    }

    /**
     * Calculates the base fee plus the per-kilometre charge.
     *
     * @param order the order being delivered
     * @param distanceKm the delivery distance in kilometres
     * @param now the current date and time
     * @return the calculated delivery fee
     * @throws IllegalArgumentException if distanceKm is negative
     */
    @Override
    public double calculateFee(
            Order order,
            double distanceKm,
            LocalDateTime now) {

        if (distanceKm < 0) {
            throw new IllegalArgumentException(
                "Distance cannot be negative"
            );
        }

        return baseFee + (distanceKm * ratePerKm);
    }
}
