import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import services.OrderService;
import services.ReassignmentService;
import utils.FakeTimeProvider;

class ReassignmentServiceTest {
    private static final LocalDateTime TEST_TIME =
            LocalDateTime.of(2026, 11, 28, 12, 0);

    @Test
    void offlinePartnerWithReplacementReassignsOrder() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner offlinePartner = createPartner("P1");
        DeliveryPartner replacement = createPartner("P2");
        AllocationService allocation = allocationService(
                List.of(offlinePartner, replacement));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService service = new ReassignmentService(orders);
        Order order = placeOrder(orders, "Meal");

        assertEquals(1, service.handlePartnerOffline(offlinePartner));

        assertEquals(PartnerStatus.OFFLINE, offlinePartner.getStatus());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(replacement, order.getAssignedPartner());
        assertTrue(offlinePartner.getCurrentOrders().isEmpty());
        assertEquals(List.of(order), replacement.getCurrentOrders());
    }

    @Test
    void partnerWithTwoOrdersCanGoOfflineWithoutConcurrentModification() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner offlinePartner = createPartner("P1");
        DeliveryPartner replacement = createPartner("P2");
        AllocationService allocation = allocationService(
                List.of(offlinePartner, replacement));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService service = new ReassignmentService(orders);
        Order first = placeOrder(orders, "First");
        Order second = placeOrder(orders, "Second");
        assertEquals(List.of(first, second), offlinePartner.getCurrentOrders());

        assertEquals(2, service.handlePartnerOffline(offlinePartner));

        assertTrue(offlinePartner.getCurrentOrders().isEmpty());
        assertSame(replacement, first.getAssignedPartner());
        assertSame(replacement, second.getAssignedPartner());
        assertEquals(List.of(first, second), replacement.getCurrentOrders());
    }

    @Test
    void offlineOrdersRemainReassigningUntilAReplacementCanBeRetried() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner offlinePartner = createPartner("P1");
        AllocationService allocation = allocationService(List.of(offlinePartner));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService service = new ReassignmentService(orders);
        Order order = placeOrder(orders, "Meal");
        List<Order> previousOrders = List.copyOf(
                offlinePartner.getCurrentOrders());

        assertEquals(0, service.handlePartnerOffline(offlinePartner));

        assertEquals(OrderStatus.REASSIGNING, order.getStatus());
        assertSame(offlinePartner, order.getAssignedPartner());
        assertEquals(previousOrders, offlinePartner.getCurrentOrders());
        assertEquals(0, service.retryPendingReassignments());

        DeliveryPartner replacement = createPartner("P2");
        allocation.addPartner(replacement);
        assertEquals(1, service.retryPendingReassignments());

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(replacement, order.getAssignedPartner());
        assertTrue(offlinePartner.getCurrentOrders().isEmpty());
    }

    @Test
    void pickedUpAndDelayedOrdersStayWithPartnerWhenPartnerGoesOffline() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner partner = createPartner("P1");
        AllocationService allocation = allocationService(List.of(partner));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService service = new ReassignmentService(orders);
        Order pickedUpOrder = placeOrder(orders, "Picked up");
        orders.markPickedUp(pickedUpOrder.getId());
        Order delayedOrder = placeOrder(orders, "Delayed");
        orders.markPickedUp(delayedOrder.getId());
        orders.markDelayed(delayedOrder.getId());

        assertEquals(0, service.handlePartnerOffline(partner));

        assertEquals(OrderStatus.PICKED_UP, pickedUpOrder.getStatus());
        assertEquals(OrderStatus.DELAYED, delayedOrder.getStatus());
        assertSame(partner, pickedUpOrder.getAssignedPartner());
        assertSame(partner, delayedOrder.getAssignedPartner());
        assertEquals(List.of(pickedUpOrder, delayedOrder),
                partner.getCurrentOrders());
        assertEquals(PartnerStatus.OFFLINE, partner.getStatus());
    }

    @Test
    void deliveredAndCancelledOrdersAreUntouchedWhenPartnerGoesOffline() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner partner = createPartner("P1");
        AllocationService allocation = allocationService(List.of(partner));
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService service = new ReassignmentService(orders);
        Order delivered = placeOrder(orders, "Delivered");
        orders.markPickedUp(delivered.getId());
        orders.markDelivered(delivered.getId());
        Order cancelled = placeOrder(orders, "Cancelled");
        orders.cancelOrder(cancelled.getId());

        assertEquals(0, service.handlePartnerOffline(partner));

        assertEquals(OrderStatus.DELIVERED, delivered.getStatus());
        assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
        assertNull(delivered.getAssignedPartner());
        assertNull(cancelled.getAssignedPartner());
        assertTrue(partner.getCurrentOrders().isEmpty());
    }

    @Test
    void offlinePartnerAndNullInputsAreRejected() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        AllocationService allocation = allocationService(List.of());
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService service = new ReassignmentService(orders);
        DeliveryPartner partner = createPartner("P1");
        partner.setStatus(PartnerStatus.OFFLINE);

        assertThrows(IllegalStateException.class,
                () -> service.handlePartnerOffline(partner));
        assertThrows(NullPointerException.class,
                () -> service.handlePartnerOffline(null));
        assertThrows(NullPointerException.class,
                () -> new ReassignmentService(null));
    }

    private AllocationService allocationService(List<DeliveryPartner> partners) {
        return new AllocationService(partners, new NearestPartnerAllocation());
    }

    private OrderService orderService(AllocationService allocation,
                                      FakeTimeProvider timeProvider) {
        return new OrderService(
                allocation,
                new DeliveryFeeCalculator(new fees.FlatRateFee(), timeProvider),
                timeProvider);
    }

    private Order placeOrder(OrderService orderService, String item) {
        return orderService.placeOrder(
                customer(), restaurant(), List.of(item), 100.0);
    }

    private DeliveryPartner createPartner(String id) {
        return new DeliveryPartner(
                id, "Partner " + id, new Location(0.0, 0.0),
                PartnerCategory.BIKE, PartnerStatus.AVAILABLE, 4.5);
    }

    private Customer customer() {
        return new Customer("C1", "Customer", new Location(3.0, 4.0));
    }

    private Restaurant restaurant() {
        return new Restaurant("R1", "Restaurant",
                new Location(0.0, 0.0), true);
    }
}
