package services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import allocation.CapacityBasedAllocation;
import allocation.NearestPartnerAllocation;
import enums.OrderStatus;
import enums.PartnerStatus;
import exceptions.NoPartnerAvailableException;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import models.Customer;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import models.PartnerCategory;
import models.Restaurant;
import org.junit.jupiter.api.Test;

class AllocationServiceTest {

    @Test
    void eligiblePartnerIsBooked() {
        Order order = createOrder("eligible");
        DeliveryPartner partner = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);

        DeliveryPartner assigned = new AllocationService(
                List.of(partner), new NearestPartnerAllocation()).assign(order);

        assertEquals(partner, assigned);
        assertEquals(partner, order.getAssignedPartner());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertTrue(partner.getCurrentOrders().contains(order));
    }

    @Test
    void offlinePartnerIsSkipped() {
        Order order = createOrder("offline");
        DeliveryPartner offline = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.OFFLINE, 0);

        AllocationService service = new AllocationService(
                List.of(offline), new NearestPartnerAllocation());

        assertTrue(service.getEligiblePartners(order, new HashSet<>()).isEmpty());
        assertThrows(NoPartnerAvailableException.class, () -> service.assign(order));
    }

    @Test
    void fullCapacityPartnerIsSkipped() {
        Order order = createOrder("full");
        DeliveryPartner full = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        while (full.getCurrentOrders().size()
                < full.getCategory().getMaxCapacity()) {
            full.addOrder(createOrder("full-occupied-" + full.getCurrentOrders().size()));
        }

        AllocationService service = new AllocationService(
                List.of(full), new NearestPartnerAllocation());

        assertTrue(service.getEligiblePartners(order, new HashSet<>()).isEmpty());
        assertThrows(NoPartnerAvailableException.class, () -> service.assign(order));
    }

    @Test
    void outOfRangePartnerIsSkipped() {
        Order order = createOrder("out-of-range");
        DeliveryPartner outOfRange = createPartner(
                "P1",
                new Location(
                        PartnerCategory.BIKE.getMaxRangeKm() + 1,
                        0),
                PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE,
                0);

        AllocationService service = new AllocationService(
                List.of(outOfRange), new NearestPartnerAllocation());

        assertTrue(service.getEligiblePartners(order, new HashSet<>()).isEmpty());
        assertThrows(NoPartnerAvailableException.class, () -> service.assign(order));
    }

    @Test
    void alreadyAssignedOrderIsRejected() {
        Order order = createOrder("already-assigned");
        DeliveryPartner partner = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                List.of(partner), new NearestPartnerAllocation());
        service.assign(order);

        assertThrows(IllegalStateException.class, () -> service.assign(order));
    }

    @Test
    void reassignExcludesPreviousPartner() {
        Order order = createOrder("reassign");
        DeliveryPartner previous = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        DeliveryPartner replacement = createPartner(
                "P2", new Location(2, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                List.of(previous, replacement), new NearestPartnerAllocation());
        service.assign(order);

        DeliveryPartner result = service.reassign(order);

        assertEquals(replacement, result);
        assertEquals(replacement, order.getAssignedPartner());
        assertTrue(previous.getCurrentOrders().isEmpty());
    }

    @Test
    void reassignWithNoReplacementChangesNothing() {
        Order order = createOrder("no-replacement");
        DeliveryPartner previous = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                List.of(previous), new NearestPartnerAllocation());
        service.assign(order);
        PartnerStatus statusBefore = previous.getStatus();
        int orderCountBefore = previous.getCurrentOrders().size();

        assertThrows(NoPartnerAvailableException.class,
                () -> service.reassign(order));

        assertEquals(previous, order.getAssignedPartner());
        assertEquals(statusBefore, previous.getStatus());
        assertEquals(orderCountBefore, previous.getCurrentOrders().size());
    }

    @Test
    void releaseFreesCapacityAndBusyBecomesAvailable() {
        Order order = createOrder("release");
        DeliveryPartner partner = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BICYCLE,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                List.of(partner), new NearestPartnerAllocation());
        service.assign(order);
        assertEquals(PartnerStatus.BUSY, partner.getStatus());

        service.release(order);

        assertNull(order.getAssignedPartner());
        assertTrue(partner.getCurrentOrders().isEmpty());
        assertEquals(PartnerStatus.AVAILABLE, partner.getStatus());
    }

    @Test
    void releaseKeepsOfflinePartnerOffline() {
        Order order = createOrder("release-offline");
        DeliveryPartner partner = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.OFFLINE, 0);
        partner.addOrder(order);
        order.setAssignedPartner(partner);
        AllocationService service = new AllocationService(
                List.of(partner), new NearestPartnerAllocation());

        service.release(order);

        assertNull(order.getAssignedPartner());
        assertTrue(partner.getCurrentOrders().isEmpty());
        assertEquals(PartnerStatus.OFFLINE, partner.getStatus());
    }

    @Test
    void strategySwapChangesChosenPartner() {
        Order order = createOrder("strategy-swap");
        DeliveryPartner closer = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        DeliveryPartner moreCapacity = createPartner(
                "P2", new Location(5, 0), PartnerCategory.PREMIUM,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                List.of(closer, moreCapacity),
                new NearestPartnerAllocation());

        DeliveryPartner nearest = service.assign(order);

        assertEquals(closer, nearest);
        service.release(order);
        service.setStrategy(new CapacityBasedAllocation());

        DeliveryPartner capacityChoice = service.assign(order);

        assertEquals(moreCapacity, capacityChoice);
    }

    @Test
    void reassignAfterPreviousPartnerGoesOffline() {
        Order order = createOrder("offline-reassign");
        DeliveryPartner previous = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        DeliveryPartner replacement = createPartner(
                "P2", new Location(2, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                List.of(previous, replacement), new NearestPartnerAllocation());
        service.assign(order);
        previous.setStatus(PartnerStatus.OFFLINE);

        DeliveryPartner result = service.reassign(order);

        assertEquals(replacement, result);
        assertEquals(PartnerStatus.OFFLINE, previous.getStatus());
        assertTrue(previous.getCurrentOrders().isEmpty());
        assertEquals(replacement, order.getAssignedPartner());
    }

    @Test
    void reassignWithoutAssignedPartnerIsRejected() {
        Order order = createOrder("unassigned-reassign");
        AllocationService service = new AllocationService(
                Collections.emptyList(), new NearestPartnerAllocation());

        IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> service.reassign(order));

        assertEquals("Order has no assigned partner to reassign",
                exception.getMessage());
    }

    @Test
    void nullStrategyIsRejected() {
        AllocationService service = new AllocationService(
                Collections.emptyList(), new NearestPartnerAllocation());

        assertThrows(NullPointerException.class, () -> service.setStrategy(null));
    }

    @Test
    void nullPartnerListIsRejected() {
        assertThrows(NullPointerException.class,
                () -> new AllocationService(null, new NearestPartnerAllocation()));
    }

    @Test
    void nullStrategyInConstructorIsRejected() {
        assertThrows(NullPointerException.class,
                () -> new AllocationService(Collections.emptyList(), null));
    }

    @Test
    void partnerAtMaximumRangeIsEligible() {
        Order order = createOrder("range-boundary");
        PartnerCategory category = PartnerCategory.BIKE;
        DeliveryPartner partner = createPartner(
                "P1",
                new Location(category.getMaxRangeKm(), 0),
                category,
                PartnerStatus.AVAILABLE,
                0);
        AllocationService service = new AllocationService(
                List.of(partner), new NearestPartnerAllocation());

        assertEquals(partner, service.assign(order));
    }

    @Test
    void addPartnerMakesPartnerEligibleAndIgnoresDuplicate() {
        Order order = createOrder("added-partner");
        DeliveryPartner partner = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                Collections.emptyList(), new NearestPartnerAllocation());

        service.addPartner(partner);
        service.addPartner(partner);

        assertEquals(1, service.getEligiblePartners(
                order, new HashSet<>()).size());
        assertEquals(partner, service.assign(order));
    }

    @Test
    void addNullPartnerIsRejected() {
        AllocationService service = new AllocationService(
                Collections.emptyList(), new NearestPartnerAllocation());

        assertThrows(NullPointerException.class, () -> service.addPartner(null));
    }

    @Test
    void nonEligibleStrategyResultIsRejectedWithoutMutation() {
        Order order = createOrder("invalid-strategy");
        DeliveryPartner candidate = createPartner(
                "P1", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        DeliveryPartner outsider = createPartner(
                "P2", new Location(1, 0), PartnerCategory.BIKE,
                PartnerStatus.AVAILABLE, 0);
        AllocationService service = new AllocationService(
                List.of(candidate),
                (allocationOrder, candidates) -> java.util.Optional.of(outsider));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> service.assign(order));

        assertEquals("Strategy returned a non-eligible partner",
                exception.getMessage());
        assertNull(order.getAssignedPartner());
        assertEquals(OrderStatus.PLACED, order.getStatus());
        assertTrue(candidate.getCurrentOrders().isEmpty());
        assertEquals(PartnerStatus.AVAILABLE, candidate.getStatus());
        assertTrue(outsider.getCurrentOrders().isEmpty());
        assertEquals(PartnerStatus.AVAILABLE, outsider.getStatus());
    }

    @Test
    void noPartnerAvailableMessageContainsOrderId() {
        Order order = createOrder("missing-partner");
        AllocationService service = new AllocationService(
                Collections.emptyList(), new NearestPartnerAllocation());

        NoPartnerAvailableException exception = assertThrows(
                NoPartnerAvailableException.class, () -> service.assign(order));

        assertTrue(exception.getMessage().contains(order.getId()));
    }

    @Test
    void assignSetsBusyAtCapacityAndAvailableWithFreeCapacity() {
        PartnerCategory category = PartnerCategory.BIKE;
        Order fullOrder = createOrder("capacity-full");
        DeliveryPartner almostFull = createPartner(
                "P1", new Location(1, 0), category,
                PartnerStatus.AVAILABLE, category.getMaxCapacity() - 1);
        AllocationService fullService = new AllocationService(
                List.of(almostFull), new NearestPartnerAllocation());

        fullService.assign(fullOrder);

        assertEquals(PartnerStatus.BUSY, almostFull.getStatus());

        Order availableOrder = createOrder("capacity-available");
        DeliveryPartner hasRoom = createPartner(
                "P2", new Location(1, 0), category,
                PartnerStatus.AVAILABLE, 0);
        AllocationService availableService = new AllocationService(
                List.of(hasRoom), new NearestPartnerAllocation());

        availableService.assign(availableOrder);

        assertEquals(PartnerStatus.AVAILABLE, hasRoom.getStatus());
    }

    private Order createOrder(String id) {
        Location restaurantLocation = new Location(0, 0);
        Customer customer = new Customer(
                "C1", "Customer", new Location(1, 1));
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", restaurantLocation, true);
        return new Order(id, customer, restaurant, List.of(), 100.0);
    }

    private DeliveryPartner createPartner(String id, Location location,
                                          PartnerCategory category,
                                          PartnerStatus status,
                                          int occupiedOrders) {
        DeliveryPartner partner = new DeliveryPartner(
                id, "Partner", location, category, status, 4.8);
        for (int i = 0; i < occupiedOrders; i++) {
            partner.addOrder(createOrder(id + "-occupied-" + i));
        }
        return partner;
    }
}
