package fees;

import java.time.LocalDateTime;
import models.Order;

/**
 * Calculates a fixed delivery fee regardless of distance.
 */
public class FlatRateFee implements DeliveryFeeStrategy {

    private final double flatRate = 40.0;

    /**
     * Creates a flat-rate fee strategy.
     */
    public FlatRateFee() {
    }

    /**
     * Calculates the fixed delivery fee.
     *
     * @param order the order being delivered
     * @param distanceKm the delivery distance in kilometres
     * @param now the current date and time
     * @return the fixed delivery fee
     */
    @Override
    public double calculateFee(
            Order order,
            double distanceKm,
            LocalDateTime now) {

        return flatRate;
    }
}
