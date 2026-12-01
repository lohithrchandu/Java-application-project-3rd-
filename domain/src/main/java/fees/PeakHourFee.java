package fees;

import java.time.LocalDateTime;
import models.Order;

/**
 * Adds a surcharge during peak delivery hours.
 */
public class PeakHourFee implements DeliveryFeeStrategy {

    private final double baseFee = 20.0;
    private final double ratePerKm = 5.0;
    private final double peakSurcharge = 20.0;

    /**
     * Creates a peak-hour fee strategy.
     */
    public PeakHourFee() {
    }

    /**
     * Calculates the distance fee and adds a surcharge from 18:00 until 22:00.
     *
     * @param order the order being delivered
     * @param distanceKm the delivery distance in kilometres
     * @param now the current date and time
     * @return the calculated delivery fee
     */
    @Override
    public double calculateFee(
            Order order,
            double distanceKm,
            LocalDateTime now) {

        double fee = baseFee + (distanceKm * ratePerKm);

        int hour = now.getHour();

        if (hour >= 18 && hour < 22) {
            fee += peakSurcharge;
        }

        return fee;
    }
}
