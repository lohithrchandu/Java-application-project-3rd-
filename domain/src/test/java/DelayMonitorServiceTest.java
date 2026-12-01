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
import services.DelayMonitorService;
import services.DelayReport;
import services.DeliveryFeeCalculator;
import services.OrderService;
import services.PartnerService;
import services.ReassignmentService;
import utils.FakeTimeProvider;

class DelayMonitorServiceTest {
    private static final LocalDateTime TEST_TIME =
            LocalDateTime.of(2026, 11, 28, 12, 0);

    @Test
    void findDelayedOrdersUsesStrictExpectedByBoundary() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        OrderService orders = orderService(
                List.of(createPartner("P1")), timeProvider);
        DelayMonitorService monitor =
                new DelayMonitorService(orders, timeProvider);
        Order order = placeOrder(orders, "Meal");

        timeProvider.setTime(order.getExpectedBy());
        assertTrue(monitor.findDelayedOrders().isEmpty());

        timeProvider.advanceMinutes(1);
        List<Order> lateOrders = monitor.findDelayedOrders();
        assertEquals(List.of(order), lateOrders);
        assertThrows(UnsupportedOperationException.class,
                () -> lateOrders.add(order));
    }

    @Test
    void lateAssignedOrderIsReassignedAndNotRepeatedAfterReset() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner previous = createPartner("P1");
        DeliveryPartner replacement = createPartner("P2");
        OrderService orders = orderService(
                List.of(previous, replacement), timeProvider);
        DelayMonitorService monitor =
                new DelayMonitorService(orders, timeProvider);
        Order order = placeOrder(orders, "Meal");
        timeProvider.setTime(order.getExpectedBy().plusMinutes(1));
        LocalDateTime lateTime = timeProvider.now();

        DelayReport firstReport = monitor.handleDelays();

        assertEquals(1, firstReport.reassignedCount());
        assertEquals(0, firstReport.failedReassignmentCount());
        assertSame(replacement, order.getAssignedPartner());
        assertEquals(lateTime.plusMinutes(45), order.getExpectedBy());

        DelayReport secondReport = monitor.handleDelays();

        assertEquals(0, secondReport.reassignedCount());
        assertEquals(0, secondReport.failedReassignmentCount());
        assertTrue(monitor.findDelayedOrders().isEmpty());
    }

    @Test
    void latePickedUpOrderBecomesDelayedAndIsNotReportedAgain() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        OrderService orders = orderService(
                List.of(createPartner("P1")), timeProvider);
        DelayMonitorService monitor =
                new DelayMonitorService(orders, timeProvider);
        Order order = placeOrder(orders, "Meal");
        orders.markPickedUp(order.getId());
        timeProvider.setTime(order.getExpectedBy().plusMinutes(1));

        DelayReport report = monitor.handleDelays();

        assertEquals(1, report.markedDelayedCount());
        assertEquals(OrderStatus.DELAYED, order.getStatus());
        assertTrue(monitor.findDelayedOrders().isEmpty());
    }

    @Test
    void onTimeAndFinishedOrPendingStatesAreUntouched() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        OrderService orders = orderService(
                List.of(createPartner("P1"), createPartner("P2")),
                timeProvider);
        DelayMonitorService monitor =
                new DelayMonitorService(orders, timeProvider);
        Order onTime = placeOrder(orders, "On time");
        Order delivered = placeOrder(orders, "Delivered");
        orders.markPickedUp(delivered.getId());
        orders.markDelivered(delivered.getId());
        Order cancelled = placeOrder(orders, "Cancelled");
        orders.cancelOrder(cancelled.getId());
        Order delayed = placeOrder(orders, "Delayed");
        orders.markPickedUp(delayed.getId());
        orders.markDelayed(delayed.getId());
        Order reassigning = placeOrder(orders, "Reassigning");
        reassigning.setStatus(OrderStatus.REASSIGNING);

        timeProvider.advanceMinutes(46);
        onTime.setExpectedBy(timeProvider.now().plusMinutes(10));

        assertTrue(monitor.findDelayedOrders().isEmpty());
        DelayReport report = monitor.handleDelays();

        assertEquals(0, report.reassignedCount());
        assertEquals(0, report.markedDelayedCount());
        assertEquals(0, report.failedReassignmentCount());
        assertEquals(OrderStatus.ASSIGNED, onTime.getStatus());
        assertEquals(OrderStatus.DELIVERED, delivered.getStatus());
        assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
        assertEquals(OrderStatus.DELAYED, delayed.getStatus());
        assertEquals(OrderStatus.REASSIGNING, reassigning.getStatus());
    }

    @Test
    void lateAssignedOrderWithoutReplacementIsCountedAsFailed() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner partner = createPartner("P1");
        OrderService orders = orderService(List.of(partner), timeProvider);
        DelayMonitorService monitor =
                new DelayMonitorService(orders, timeProvider);
        Order order = placeOrder(orders, "Meal");
        List<Order> partnerOrders = List.copyOf(partner.getCurrentOrders());
        LocalDateTime expectedBy = order.getExpectedBy();
        timeProvider.setTime(order.getExpectedBy().plusMinutes(1));

        DelayReport report = monitor.handleDelays();

        assertEquals(0, report.reassignedCount());
        assertEquals(1, report.failedReassignmentCount());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(partnerOrders, partner.getCurrentOrders());
        assertEquals(expectedBy, order.getExpectedBy());

        orders.markPickedUp(order.getId());
        orders.markDelivered(order.getId());

        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        assertNull(order.getAssignedPartner());
        assertTrue(partner.getCurrentOrders().isEmpty());
    }

    @Test
    void lateAssignedOrderRetriesAndResetsAfterReplacementIsRegistered() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        AllocationService allocation = new AllocationService(
                List.of(), new NearestPartnerAllocation());
        OrderService orders = orderService(allocation, timeProvider);
        ReassignmentService reassignments = new ReassignmentService(orders);
        PartnerService partners = new PartnerService(
                allocation, reassignments, orders);
        DeliveryPartner previous = createPartner("P1");
        partners.registerPartner(previous);
        DelayMonitorService monitor =
                new DelayMonitorService(orders, timeProvider);
        Order order = placeOrder(orders, "Meal");
        timeProvider.setTime(order.getExpectedBy().plusMinutes(1));
        LocalDateTime lateTime = timeProvider.now();

        DelayReport firstReport = monitor.handleDelays();
        DelayReport secondReport = monitor.handleDelays();

        assertEquals(1, firstReport.failedReassignmentCount());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertEquals(1, secondReport.failedReassignmentCount());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(previous, order.getAssignedPartner());

        DeliveryPartner replacement = createPartner("P2");
        partners.registerPartner(replacement);
        DelayReport replacementReport = monitor.handleDelays();

        assertEquals(1, replacementReport.reassignedCount());
        assertEquals(0, replacementReport.failedReassignmentCount());
        assertSame(replacement, order.getAssignedPartner());
        assertEquals(lateTime.plusMinutes(45), order.getExpectedBy());
    }

    @Test
    void lateAssignedOrderWithOfflinePartnerStaysReassigning() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        DeliveryPartner partner = createPartner("P1");
        OrderService orders = orderService(List.of(partner), timeProvider);
        DelayMonitorService monitor =
                new DelayMonitorService(orders, timeProvider);
        Order order = placeOrder(orders, "Meal");
        List<Order> partnerOrders = List.copyOf(partner.getCurrentOrders());
        timeProvider.setTime(order.getExpectedBy().plusMinutes(1));
        partner.setStatus(PartnerStatus.OFFLINE);

        DelayReport report = monitor.handleDelays();

        assertEquals(1, report.failedReassignmentCount());
        assertEquals(OrderStatus.REASSIGNING, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(partnerOrders, partner.getCurrentOrders());
    }

    @Test
    void constructorRejectsNullDependencies() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(TEST_TIME);
        OrderService orders = orderService(List.of(), timeProvider);

        assertThrows(NullPointerException.class,
                () -> new DelayMonitorService(null, timeProvider));
        assertThrows(NullPointerException.class,
                () -> new DelayMonitorService(orders, null));
    }

    private OrderService orderService(List<DeliveryPartner> partners,
                                      FakeTimeProvider timeProvider) {
        AllocationService allocation = new AllocationService(
                partners, new NearestPartnerAllocation());
        return orderService(allocation, timeProvider);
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
        return new DeliveryPartner(
                id, "Partner " + id, new Location(0.0, 0.0),
                PartnerCategory.PREMIUM, PartnerStatus.AVAILABLE, 4.5);
    }

    private Customer customer() {
        return new Customer("C1", "Customer", new Location(3.0, 4.0));
    }

    private Restaurant restaurant() {
        return new Restaurant("R1", "Restaurant",
                new Location(0.0, 0.0), true);
    }
}
