package allocation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import enums.OrderStatus;
import enums.PartnerStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import models.Customer;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import models.PartnerCategory;
import models.Restaurant;
import org.junit.jupiter.api.Test;

class NearestPartnerAllocationTest {
    private static final AtomicInteger ORDER_IDS = new AtomicInteger();

    @Test
    void closestPartnerWins() {
        Order order = createOrder(0, 0);
        DeliveryPartner farther = createPartner(
                "P2", new Location(4, 0), PartnerCategory.BIKE, 4.8);
        DeliveryPartner closer = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE, 4.5);

        var result = new NearestPartnerAllocation()
                .allocate(order, List.of(farther, closer));

        assertTrue(result.isPresent());
        assertEquals("P1", result.get().getId());
    }

    @Test
    void higherRatingWinsDistanceTie() {
        Order order = createOrder(0, 0);
        DeliveryPartner lowerRating = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE, 4.5);
        DeliveryPartner higherRating = createPartner(
                "P2", new Location(-1, 0), PartnerCategory.BIKE, 4.9);

        var result = new NearestPartnerAllocation()
                .allocate(order, List.of(lowerRating, higherRating));

        assertEquals("P2", result.get().getId());
    }

    @Test
    void lowerPartnerIdWinsDistanceAndRatingTie() {
        Order order = createOrder(0, 0);
        DeliveryPartner idTwo = createPartner(
                "P2", new Location(1, 0), PartnerCategory.BIKE, 4.8);
        DeliveryPartner idOne = createPartner(
                "P1", new Location(-1, 0), PartnerCategory.BIKE, 4.8);

        var result = new NearestPartnerAllocation()
                .allocate(order, List.of(idTwo, idOne));

        assertEquals("P1", result.get().getId());
    }

    @Test
    void emptyCandidateListReturnsEmpty() {
        Order order = createOrder(0, 0);

        var result = new NearestPartnerAllocation()
                .allocate(order, Collections.emptyList());

        assertFalse(result.isPresent());
    }

    @Test
    void nullArgumentsThrowNullPointerException() {
        Order order = createOrder(0, 0);
        NearestPartnerAllocation strategy = new NearestPartnerAllocation();

        assertThrows(NullPointerException.class,
                () -> strategy.allocate(null, Collections.emptyList()));
        assertThrows(NullPointerException.class,
                () -> strategy.allocate(order, null));
    }

    @Test
    void allocationDoesNotMutateOrderOrPartners() {
        Order order = createOrder(0, 0);
        DeliveryPartner partner = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE, 4.8);
        List<DeliveryPartner> candidates = new ArrayList<>(List.of(partner));
        DeliveryPartner partnerBefore = partner;
        OrderStatus statusBefore = order.getStatus();

        new NearestPartnerAllocation().allocate(order, candidates);

        assertEquals(partnerBefore, partner);
        assertEquals(statusBefore, order.getStatus());
        assertEquals(List.of(partner), candidates);
        assertEquals(0, partner.getCurrentOrders().size());
        assertEquals(PartnerStatus.AVAILABLE, partner.getStatus());
        assertNull(order.getAssignedPartner());
    }

    private Order createOrder(double restaurantX, double restaurantY) {
        Location customerLocation = new Location(restaurantX + 1, restaurantY);
        Customer customer = new Customer("C1", "Customer", customerLocation);
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant",
                new Location(restaurantX, restaurantY), true);
        return new Order("O" + ORDER_IDS.incrementAndGet(),
                customer, restaurant, List.of(), 100.0);
    }

    private DeliveryPartner createPartner(String id, Location location,
                                          PartnerCategory category, double rating) {
        return new DeliveryPartner(
                id, "Partner", location, category, PartnerStatus.AVAILABLE, rating);
    }
}
