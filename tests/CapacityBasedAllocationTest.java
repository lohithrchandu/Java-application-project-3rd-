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

class CapacityBasedAllocationTest {
    private static final AtomicInteger ORDER_IDS = new AtomicInteger();

    @Test
    void mostFreeCapacityWins() {
        Order order = createOrder();
        DeliveryPartner lessFree = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE, 1);
        DeliveryPartner moreFree = createPartner(
                "P2", new Location(2, 0), PartnerCategory.PREMIUM, 0);

        var result = new CapacityBasedAllocation()
                .allocate(order, List.of(lessFree, moreFree));

        assertTrue(result.isPresent());
        assertEquals("P2", result.get().getId());
    }

    @Test
    void closerPartnerWinsCapacityTie() {
        Order order = createOrder();
        DeliveryPartner farther = createPartner(
                "P1", new Location(5, 0), PartnerCategory.BIKE, 0);
        DeliveryPartner closer = createPartner(
                "P2", new Location(1, 0), PartnerCategory.BIKE, 0);

        var result = new CapacityBasedAllocation()
                .allocate(order, List.of(farther, closer));

        assertEquals("P2", result.get().getId());
    }

    @Test
    void lowerPartnerIdWinsFreeCapacityAndDistanceTie() {
        Order order = createOrder();
        DeliveryPartner idTwo = createPartner(
                "P2", new Location(1, 0), PartnerCategory.BIKE, 0);
        DeliveryPartner idOne = createPartner(
                "P1", new Location(-1, 0), PartnerCategory.BIKE, 0);

        var result = new CapacityBasedAllocation()
                .allocate(order, List.of(idTwo, idOne));

        assertEquals("P1", result.get().getId());
    }

    @Test
    void emptyCandidateListReturnsEmpty() {
        var result = new CapacityBasedAllocation()
                .allocate(createOrder(), Collections.emptyList());

        assertFalse(result.isPresent());
    }

    @Test
    void nullArgumentsThrowNullPointerException() {
        Order order = createOrder();
        CapacityBasedAllocation strategy = new CapacityBasedAllocation();

        assertThrows(NullPointerException.class,
                () -> strategy.allocate(null, Collections.emptyList()));
        assertThrows(NullPointerException.class,
                () -> strategy.allocate(order, null));
    }

    @Test
    void allocationDoesNotMutateOrderOrPartners() {
        Order order = createOrder();
        DeliveryPartner partner = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE, 0);
        List<DeliveryPartner> candidates = new ArrayList<>(List.of(partner));
        OrderStatus statusBefore = order.getStatus();
        PartnerStatus partnerStatusBefore = partner.getStatus();
        List<Order> ordersBefore = new ArrayList<>(partner.getCurrentOrders());

        new CapacityBasedAllocation().allocate(order, candidates);

        assertEquals(statusBefore, order.getStatus());
        assertNull(order.getAssignedPartner());
        assertEquals(partnerStatusBefore, partner.getStatus());
        assertEquals(ordersBefore, partner.getCurrentOrders());
        assertEquals(List.of(partner), candidates);
    }

    private Order createOrder() {
        Location restaurantLocation = new Location(0, 0);
        Customer customer = new Customer(
                "C1", "Customer", new Location(1, 1));
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", restaurantLocation, true);
        return new Order("O" + ORDER_IDS.incrementAndGet(),
                customer, restaurant, List.of(), 100.0);
    }

    private DeliveryPartner createPartner(String id, Location location,
                                          PartnerCategory category,
                                          int occupiedOrders) {
        DeliveryPartner partner = new DeliveryPartner(
                id, "Partner", location, category, PartnerStatus.AVAILABLE, 4.8);
        for (int i = 0; i < occupiedOrders; i++) {
            partner.addOrder(createOrder());
        }
        return partner;
    }
}
