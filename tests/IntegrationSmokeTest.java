import static org.junit.jupiter.api.Assertions.assertEquals;

import allocation.CapacityBasedAllocation;
import allocation.NearestPartnerAllocation;
import enums.OrderStatus;
import enums.PartnerStatus;
import java.time.LocalDateTime;
import java.util.List;
import models.Customer;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import models.PartnerCategory;
import models.Restaurant;
import org.junit.jupiter.api.Test;
import services.AllocationService;
import services.DeliveryFeeCalculator;
import fees.FlatRateFee;
import fees.PeakHourFee;
import utils.DistanceCalculator;
import utils.FakeTimeProvider;

class IntegrationSmokeTest {

    @Test
    void sharedOrderConnectsDistanceFeeAndAllocation() {
        Customer customer = new Customer(
                "C-SMOKE", "Customer", new Location(6.0, 8.0));
        Restaurant restaurant = new Restaurant(
                "R-SMOKE", "Restaurant", new Location(0.0, 0.0), true);
        Order order = new Order(
                "O-SMOKE", customer, restaurant, List.of("Meal"), 250.0);

        DeliveryPartner closer = new DeliveryPartner(
                "P1", "Closer", new Location(2.0, 0.0),
                PartnerCategory.BIKE, PartnerStatus.AVAILABLE, 4.7);
        DeliveryPartner moreCapacity = new DeliveryPartner(
                "P2", "More capacity", new Location(9.0, 0.0),
                PartnerCategory.PREMIUM, PartnerStatus.AVAILABLE, 4.9);

        double distanceKm = DistanceCalculator.distance(
                restaurant.getLocation(), customer.getLocation());
        DeliveryFeeCalculator feeCalculator = new DeliveryFeeCalculator(
                new PeakHourFee(),
                new FakeTimeProvider(LocalDateTime.of(2026, 11, 28, 18, 30)));
        order.setFee(feeCalculator.calculate(order, distanceKm));
        assertEquals(90.0, order.getFee());

        AllocationService allocationService = new AllocationService(
                List.of(closer, moreCapacity), new NearestPartnerAllocation());
        DeliveryPartner assigned = allocationService.assign(order);

        assertEquals(closer, assigned);
        assertEquals(closer, order.getAssignedPartner());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());

        feeCalculator.setStrategy(new FlatRateFee());
        order.setFee(feeCalculator.calculate(order, distanceKm));
        assertEquals(40.0, order.getFee());

        allocationService.setStrategy(new CapacityBasedAllocation());
        allocationService.release(order);
        DeliveryPartner reassigned = allocationService.assign(order);

        assertEquals(moreCapacity, reassigned);
        assertEquals(moreCapacity, order.getAssignedPartner());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
    }

    // OrderService will do this orchestration later.
}
