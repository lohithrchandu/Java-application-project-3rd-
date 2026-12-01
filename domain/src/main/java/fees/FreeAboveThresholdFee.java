package fees;

import java.time.LocalDateTime;
import models.Order;

/**
 * Waives the delivery fee when the order reaches the free-delivery threshold.
 */
public class FreeAboveThresholdFee implements DeliveryFeeStrategy {

    private final double threshold = 500.0;

    /**
     * Creates a threshold-based fee strategy.
     */
    public FreeAboveThresholdFee() {
    }

    /**
     * Calculates a distance fee below the threshold and no fee at or above it.
     *
     * @param order the order being delivered
     * @param distanceKm the delivery distance in kilometres
     * @param now the current date and time
     * @return zero at or above the threshold, otherwise the distance fee
     */
    @Override
    public double calculateFee(
            Order order,
            double distanceKm,
            LocalDateTime now) {

        if (order.getTotalAmount() >= threshold) {
            return 0.0;
        }

        return 20.0 + (distanceKm * 5.0);
    }
}
