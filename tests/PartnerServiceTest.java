import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import allocation.NearestPartnerAllocation;
import enums.OrderStatus;
import enums.PartnerStatus;
import exceptions.NoPartnerAvailableException;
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
import services.OrderService;
import services.PartnerService;
import services.ReassignmentService;
import utils.FakeTimeProvider;

class PartnerServiceTest {
    private static final LocalDateTime TEST_TIME =
            LocalDateTime.of(2026, 11, 28, 12, 0);

    @Test
    void registerPartnerStoresPartnerAndRejectsNullOrDuplicateId() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        AllocationService allocation = allocationService(List.of());
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments =
                new ReassignmentService(orders);
        PartnerService service = new PartnerService(
                allocation, reassignments, orders);
        DeliveryPartner partner = createPartner("P1");

        service.registerPartner(partner);

        assertSame(partner, service.getPartner("P1"));
        assertEquals(List.of(partner), service.getPartners());
        assertThrows(IllegalArgumentException.class,
                () -> service.registerPartner(createPartner("P1")));
        assertThrows(NullPointerException.class,
                () -> service.registerPartner(null));
    }

    @Test
    void getPartnerRejectsUnknownId() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        AllocationService allocation = allocationService(List.of());
        OrderService orders = orderService(allocation, timeProvider);
        PartnerService service = new PartnerService(
                allocation, new ReassignmentService(orders), orders);

        assertThrows(IllegalArgumentException.class,
                () -> service.getPartner("missing"));
    }

    @Test
    void registeringPartnerAssignsPendingAndRetriesReassignments() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner previous = createPartner("P1");
        AllocationService allocation = allocationService(List.of(previous));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments =
                new ReassignmentService(orders);
        PartnerService partners = new PartnerService(
                allocation, reassignments, orders);
        partners.registerPartner(previous);

        Order waitingForReplacement = placeOrder(orders, "Reassignment");
        assertEquals(0, partners.goOffline("P1"));
        assertEquals(OrderStatus.REASSIGNING,
                waitingForReplacement.getStatus());

        assertThrows(NoPartnerAvailableException.class,
                () -> placeOrder(orders, "Pending"));
        Order pending = orders.getOrdersByStatus(OrderStatus.PLACED).get(0);
        DeliveryPartner replacement = createPartner("P2");

        partners.registerPartner(replacement);

        assertEquals(OrderStatus.ASSIGNED, pending.getStatus());
        assertSame(replacement, pending.getAssignedPartner());
        assertEquals(OrderStatus.ASSIGNED, waitingForReplacement.getStatus());
        assertSame(replacement, waitingForReplacement.getAssignedPartner());
        assertTrue(previous.getCurrentOrders().isEmpty());
        assertTrue(replacement.getCurrentOrders().containsAll(
                List.of(pending, waitingForReplacement)));
    }

    @Test
    void goOnlineRejectsActivePartnerAndRestoresOfflinePartner() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        AllocationService allocation = allocationService(List.of());
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments =
                new ReassignmentService(orders);
        PartnerService service = new PartnerService(
                allocation, reassignments, orders);
        DeliveryPartner partner = createPartner("P1");
        service.registerPartner(partner);

        assertThrows(IllegalStateException.class,
                () -> service.goOnline("P1"));
        assertEquals(0, service.goOffline("P1"));
        assertEquals(PartnerStatus.OFFLINE, partner.getStatus());

        service.goOnline("P1");

        assertEquals(PartnerStatus.AVAILABLE, partner.getStatus());
    }

    @Test
    void goOnlineResumesItsHeldOrderBeforeDeliveryContinues() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner partner = createPartner("P1");
        AllocationService allocation = allocationService(List.of(partner));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments =
                new ReassignmentService(orders);
        PartnerService partners = new PartnerService(
                allocation, reassignments, orders);
        partners.registerPartner(partner);
        Order order = placeOrder(orders, "Meal");

        assertEquals(0, partners.goOffline("P1"));
        assertEquals(OrderStatus.REASSIGNING, order.getStatus());
        assertSame(partner, order.getAssignedPartner());

        partners.goOnline("P1");

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(List.of(order), partner.getCurrentOrders());
        orders.markPickedUp(order.getId());
        orders.markDelivered(order.getId());
        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        assertNull(order.getAssignedPartner());
    }

    @Test
    void goOnlineRestoresBusyStatusAtCapacity() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner partner = createPartner(
                "P1", PartnerCategory.BICYCLE);
        AllocationService allocation = allocationService(List.of(partner));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments =
                new ReassignmentService(orders);
        PartnerService partners = new PartnerService(
                allocation, reassignments, orders);
        partners.registerPartner(partner);
        Order order = placeOrder(orders, "Meal");
        assertEquals(PartnerStatus.BUSY, partner.getStatus());
        assertEquals(0, partners.goOffline("P1"));

        partners.goOnline("P1");

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertEquals(PartnerStatus.BUSY, partner.getStatus());
    }

    @Test
    void getPartnersReturnsUnmodifiableSnapshot() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        AllocationService allocation = allocationService(List.of());
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments =
                new ReassignmentService(orders);
        PartnerService service = new PartnerService(
                allocation, reassignments, orders);
        DeliveryPartner first = createPartner("P1");
        service.registerPartner(first);
        List<DeliveryPartner> snapshot = service.getPartners();
        DeliveryPartner second = createPartner("P2");

        service.registerPartner(second);

        assertEquals(List.of(first), snapshot);
        assertEquals(List.of(first, second), service.getPartners());
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.add(second));
    }

    @Test
    void constructorRejectsNullDependencies() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        AllocationService allocation = allocationService(List.of());
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments =
                new ReassignmentService(orders);

        assertThrows(NullPointerException.class,
                () -> new PartnerService(null, reassignments, orders));
        assertThrows(NullPointerException.class,
                () -> new PartnerService(allocation, null, orders));
        assertThrows(NullPointerException.class,
                () -> new PartnerService(allocation, reassignments, null));
    }

    private AllocationService allocationService(List<DeliveryPartner> partners) {
        return new AllocationService(partners, new NearestPartnerAllocation());
    }

    private OrderService orderService(AllocationService allocation,
                                      FakeTimeProvider timeProvider) {
        return new OrderService(
                allocation,
                new DeliveryFeeCalculator(
                        new fees.FlatRateFee(), timeProvider),
                timeProvider);
    }

    private Order placeOrder(OrderService orderService, String item) {
        return orderService.placeOrder(
                customer(), restaurant(), List.of(item), 100.0);
    }

    private DeliveryPartner createPartner(String id) {
        return createPartner(id, PartnerCategory.BIKE);
    }

    private DeliveryPartner createPartner(String id, PartnerCategory category) {
        return new DeliveryPartner(
                id, "Partner " + id, new Location(0.0, 0.0),
                category, PartnerStatus.AVAILABLE, 4.5);
    }

    private Customer customer() {
        return new Customer("C1", "Customer", new Location(3.0, 4.0));
    }

    private Restaurant restaurant() {
        return new Restaurant("R1", "Restaurant",
                new Location(0.0, 0.0), true);
    }
}
