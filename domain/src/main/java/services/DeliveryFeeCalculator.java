package services;

import fees.DeliveryFeeStrategy;
import fees.DistanceBasedFee;
import java.time.LocalDateTime;
import java.util.Objects;
import models.Order;
import utils.SystemTimeProvider;
import utils.TimeProvider;

/**
 * Applies a configured fee strategy using the current time from a provider.
 *
 * <p>This calculator keeps its own {@link TimeProvider}. Supply the same
 * {@code TimeProvider} instance to {@link OrderService} so order timestamps
 * and time-sensitive fees, such as peak-hour fees, agree.</p>
 */
public class DeliveryFeeCalculator {

    private DeliveryFeeStrategy strategy;
    private TimeProvider timeProvider;

    /**
     * Creates a calculator with the distance-based strategy and system time.
     */
    public DeliveryFeeCalculator() {
        this.strategy = new DistanceBasedFee();
        this.timeProvider = new SystemTimeProvider();
    }

    /**
     * Creates a calculator with the given strategy and time provider.
     *
     * @param strategy the fee strategy to use
     * @param timeProvider the source of the current time
     * @throws NullPointerException if strategy or timeProvider is {@code null}
     */
    public DeliveryFeeCalculator(
            DeliveryFeeStrategy strategy,
            TimeProvider timeProvider) {

        this.strategy = Objects.requireNonNull(strategy);
        this.timeProvider = Objects.requireNonNull(timeProvider);
    }

    /**
     * Calculates the delivery fee for an order and distance.
     *
     * @param order the order being delivered
     * @param distanceKm the delivery distance in kilometres
     * @return the calculated delivery fee
     * @throws NullPointerException if order is {@code null}
     * @throws IllegalArgumentException if distanceKm is negative
     */
    public double calculate(Order order, double distanceKm) {

        Objects.requireNonNull(order, "Order cannot be null");

        if (distanceKm < 0) {
            throw new IllegalArgumentException(
                "Distance cannot be negative"
            );
        }

        LocalDateTime currentTime = timeProvider.now();

        return strategy.calculateFee(
            order,
            distanceKm,
            currentTime
        );
    }

    /**
     * Changes the fee strategy.
     *
     * @param strategy the new fee strategy
     * @throws NullPointerException if strategy is {@code null}
     */
    public void setStrategy(DeliveryFeeStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy);
    }

    /**
     * Changes the source of the current time.
     *
     * @param timeProvider the new time provider
     * @throws NullPointerException if timeProvider is {@code null}
     */
    public void setTimeProvider(TimeProvider timeProvider) {
        this.timeProvider = Objects.requireNonNull(timeProvider);
    }
}
