package fees;

import java.time.LocalDateTime;
import models.Order;

/**
 * Strategy for calculating a delivery fee.
 */
public interface DeliveryFeeStrategy {

    /**
     * Calculates a delivery fee for an order.
     *
     * @param order the order being delivered
     * @param distanceKm the delivery distance in kilometres
     * @param now the current date and time
     * @return the calculated delivery fee
     */
    double calculateFee(Order order, double distanceKm, LocalDateTime now);
}
