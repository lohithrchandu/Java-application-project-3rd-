package fees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import models.Customer;
import models.Location;
import models.Order;
import models.Restaurant;
import org.junit.jupiter.api.Test;
import services.DeliveryFeeCalculator;
import utils.FakeTimeProvider;
import utils.TimeProvider;

class FeeStrategyTest {
    private static final AtomicInteger ORDER_IDS = new AtomicInteger();
    private static final LocalDateTime TEST_TIME =
            LocalDateTime.of(2026, 11, 28, 12, 0);

    @Test
    void distanceBasedFeeUsesBaseAndPerKilometreRate() {
        DistanceBasedFee strategy = new DistanceBasedFee();
        Order order = createOrder(300.0);

        assertEquals(20.0, strategy.calculateFee(order, 0.0, TEST_TIME));
        assertEquals(45.0, strategy.calculateFee(order, 5.0, TEST_TIME));
    }

    @Test
    void distanceBasedFeeRejectsNegativeDistance() {
        DistanceBasedFee strategy = new DistanceBasedFee();

        assertThrows(IllegalArgumentException.class,
                () -> strategy.calculateFee(createOrder(300.0), -1.0, TEST_TIME));
    }

    @Test
    void flatRateFeeIsIndependentOfDistance() {
        FlatRateFee strategy = new FlatRateFee();
        Order order = createOrder(300.0);

        assertEquals(40.0, strategy.calculateFee(order, 0.0, TEST_TIME));
        assertEquals(40.0, strategy.calculateFee(order, 5.0, TEST_TIME));
        assertEquals(40.0, strategy.calculateFee(order, 100.0, TEST_TIME));
    }

    @Test
    void freeAboveThresholdAppliesAtAndAboveThreshold() {
        FreeAboveThresholdFee strategy = new FreeAboveThresholdFee();

        assertEquals(45.0,
                strategy.calculateFee(createOrder(499.99), 5.0, TEST_TIME));
        assertEquals(0.0,
                strategy.calculateFee(createOrder(500.0), 5.0, TEST_TIME));
        assertEquals(0.0,
                strategy.calculateFee(createOrder(500.01), 5.0, TEST_TIME));
    }

    @Test
    void peakHourFeeUsesInclusiveStartAndExclusiveEnd() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(
                LocalDateTime.of(2026, 11, 28, 17, 59));
        DeliveryFeeCalculator calculator = new DeliveryFeeCalculator(
                new PeakHourFee(), timeProvider);
        Order order = createOrder(300.0);

        assertEquals(45.0, calculator.calculate(order, 5.0));

        timeProvider.advanceMinutes(1);
        assertEquals(65.0, calculator.calculate(order, 5.0));

        timeProvider.setTime(LocalDateTime.of(2026, 11, 28, 21, 59));
        assertEquals(65.0, calculator.calculate(order, 5.0));

        timeProvider.advanceMinutes(1);
        assertEquals(45.0, calculator.calculate(order, 5.0));
    }

    @Test
    void calculatorRejectsNullOrderAndNegativeDistance() {
        DeliveryFeeCalculator calculator = new DeliveryFeeCalculator();

        assertThrows(NullPointerException.class,
                () -> calculator.calculate(null, 5.0));
        assertThrows(IllegalArgumentException.class,
                () -> calculator.calculate(createOrder(300.0), -1.0));
    }

    @Test
    void calculatorRejectsNullStrategyAndTimeProvider() {
        DeliveryFeeStrategy strategy = new DistanceBasedFee();
        TimeProvider timeProvider = () -> TEST_TIME;

        assertThrows(NullPointerException.class,
                () -> new DeliveryFeeCalculator(null, timeProvider));
        assertThrows(NullPointerException.class,
                () -> new DeliveryFeeCalculator(strategy, null));

        DeliveryFeeCalculator calculator = new DeliveryFeeCalculator();
        assertThrows(NullPointerException.class,
                () -> calculator.setStrategy(null));
        assertThrows(NullPointerException.class,
                () -> calculator.setTimeProvider(null));
    }

    @Test
    void strategyCanBeSwappedForTheSameOrder() {
        Order order = createOrder(300.0);
        DeliveryFeeCalculator calculator = new DeliveryFeeCalculator();

        assertEquals(45.0, calculator.calculate(order, 5.0));

        calculator.setStrategy(new FlatRateFee());

        assertEquals(40.0, calculator.calculate(order, 5.0));
    }

    @Test
    void changingTimeProviderChangesPeakFee() {
        Order order = createOrder(300.0);
        DeliveryFeeCalculator calculator = new DeliveryFeeCalculator(
                new PeakHourFee(),
                new FakeTimeProvider(LocalDateTime.of(2026, 11, 28, 17, 0)));

        assertEquals(45.0, calculator.calculate(order, 5.0));

        calculator.setTimeProvider(
                new FakeTimeProvider(LocalDateTime.of(2026, 11, 28, 18, 0)));

        assertEquals(65.0, calculator.calculate(order, 5.0));
    }

    private Order createOrder(double totalAmount) {
        int orderNumber = ORDER_IDS.incrementAndGet();
        Customer customer = new Customer(
                "C-" + orderNumber, "Customer", new Location(0.0, 0.0));
        Restaurant restaurant = new Restaurant(
                "R-" + orderNumber, "Restaurant", new Location(1.0, 1.0), true);
        return new Order(
                "O-" + orderNumber, customer, restaurant, List.of(), totalAmount);
    }
}
