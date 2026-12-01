import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import allocation.NearestPartnerAllocation;
import enums.OrderStatus;
import enums.PartnerStatus;
import exceptions.InvalidOrderStateException;
import exceptions.NoPartnerAvailableException;
import exceptions.OrderNotFoundException;
import fees.DeliveryFeeStrategy;
import fees.FlatRateFee;
import fees.PeakHourFee;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import utils.FakeTimeProvider;
import utils.TimeProvider;

class OrderServiceTest {
    private static final LocalDateTime PLACED_AT =
            LocalDateTime.of(2026, 11, 28, 12, 0);

    @Test
    void constructorRejectsNullDependencies() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        AllocationService allocationService = allocationService(List.of());
        DeliveryFeeCalculator calculator = feeCalculator(
                new FlatRateFee(), timeProvider);

        assertThrows(NullPointerException.class,
                () -> new OrderService(null, calculator, timeProvider));
        assertThrows(NullPointerException.class,
                () -> new OrderService(allocationService, null, timeProvider));
        assertThrows(NullPointerException.class,
                () -> new OrderService(allocationService, calculator, null));
    }

    @Test
    void placeOrderAssignsPartnerFeeTimesAndCopiesItems() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        List<String> items = new ArrayList<>(List.of("Noodles", "Tea"));

        Order order = service.placeOrder(
                customer(), restaurant(), items, 250.0);
        items.add("Cake");

        assertEquals("ORD-1", order.getId());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertEquals(40.0, order.getFee());
        assertEquals(PLACED_AT, order.getPlacedAt());
        assertEquals(PLACED_AT.plusMinutes(45), order.getExpectedBy());
        assertEquals(List.of("Noodles", "Tea"), order.getItems());
    }

    @Test
    void placeOrderWaitingForPartnerKeepsUnassignedOrderRegistered() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(), timeProvider, new FlatRateFee());

        Order order = service.placeOrderWaitingForPartner(
                customer(), restaurant(), List.of("Noodles"), 250.0);

        assertEquals("ORD-1", order.getId());
        assertEquals(OrderStatus.PLACED, order.getStatus());
        assertNull(order.getAssignedPartner());
        assertSame(order, service.getOrder(order.getId()));
    }

    @Test
    void expectedDeliveryMinutesCanBeConfigured() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());

        service.setExpectedDeliveryMinutes(20);
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 250.0);

        assertEquals(20, service.getExpectedDeliveryMinutes());
        assertEquals(PLACED_AT.plusMinutes(20), order.getExpectedBy());
        assertThrows(IllegalArgumentException.class,
                () -> service.setExpectedDeliveryMinutes(-1));
    }

    @Test
    void placeOrderRejectsNullInputsEmptyItemsAndInvalidTotal() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());

        assertThrows(NullPointerException.class,
                () -> service.placeOrder(
                        null, restaurant(), List.of("Noodles"), 100.0));
        assertThrows(NullPointerException.class,
                () -> service.placeOrder(
                        customer(), null, List.of("Noodles"), 100.0));
        assertThrows(NullPointerException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), null, 100.0));
        assertThrows(IllegalArgumentException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of(), 100.0));
        assertThrows(NullPointerException.class,
                () -> service.placeOrder(
                        customer(), restaurant(),
                        java.util.Arrays.asList("Noodles", null), 100.0));
        assertThrows(IllegalArgumentException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of("Noodles"), -1.0));
        assertThrows(NullPointerException.class,
                () -> service.placeOrder(null, restaurant(), List.of("Noodles")));
        assertThrows(NullPointerException.class,
                () -> service.placeOrder(customer(), null, List.of("Noodles")));
        assertThrows(NullPointerException.class,
                () -> service.placeOrder(customer(), restaurant(), null));
        assertThrows(IllegalArgumentException.class,
                () -> service.placeOrder(customer(), restaurant(), List.of()));
    }

    @Test
    void closedRestaurantIsRejectedWithoutRegisteringOrConsumingId() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner(), createPartner("P2")),
                timeProvider, new FlatRateFee());
        Order first = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        Restaurant closedRestaurant = new Restaurant(
                "R2", "Closed Cafe", new Location(0.0, 0.0), false);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.placeOrder(customer(), closedRestaurant,
                        List.of("Noodles"), 100.0));

        assertEquals("Restaurant Closed Cafe is closed", exception.getMessage());
        assertEquals(1,
                service.getOrdersByStatus(OrderStatus.ASSIGNED).size());
        Order next = service.placeOrder(
                customer(), restaurant(), List.of("Tea"), 50.0);

        assertEquals("ORD-1", first.getId());
        assertEquals("ORD-2", next.getId());
        assertEquals(2,
                service.getOrdersByStatus(OrderStatus.ASSIGNED).size());
    }

    @Test
    void menuOverloadSumsPricesIncludingDuplicateItems() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true,
                Map.of("Noodles", 12.5, "Tea", 2.5));

        Order order = service.placeOrder(
                customer(), restaurant, List.of("Noodles", "Tea", "Noodles"));

        assertEquals(27.5, order.getTotalAmount());
    }

    @Test
    void menuOverloadRoundsTotalToTwoDecimalPlaces() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true,
                Map.of("Small", 0.1, "Cup", 0.2));

        Order order = service.placeOrder(
                customer(), restaurant, List.of("Small", "Cup"));

        assertEquals(0.30, order.getTotalAmount());
    }

    @Test
    void menuOverloadRejectsUnknownItemAndNamesIt() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true,
                Map.of("Noodles", 12.5));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.placeOrder(
                        customer(), restaurant, List.of("Samosa")));

        assertTrue(exception.getMessage().contains("Samosa"));
        assertTrue(service.getOrdersByStatus(OrderStatus.ASSIGNED).isEmpty());
    }

    @Test
    void menuOverloadRejectsEveryItemForAnEmptyMenu() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of("Noodles")));

        assertTrue(exception.getMessage().contains("Noodles"));
        assertTrue(service.getOrdersByStatus(OrderStatus.ASSIGNED).isEmpty());
    }

    @Test
    void failedMenuOverloadDoesNotRegisterOrConsumeId() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true,
                Map.of("Noodles", 12.5));

        assertThrows(IllegalArgumentException.class,
                () -> service.placeOrder(
                        customer(), restaurant, List.of("Unknown")));
        assertTrue(service.getOrdersByStatus(OrderStatus.ASSIGNED).isEmpty());

        Order order = service.placeOrder(
                customer(), restaurant, List.of("Noodles"));

        assertEquals("ORD-1", order.getId());
        assertEquals(1,
                service.getOrdersByStatus(OrderStatus.ASSIGNED).size());
    }

    @Test
    void menuOverloadStoresTheComputedTotalOnTheOrder() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true,
                Map.of("Meal", 18.0, "Drink", 3.0));

        Order order = service.placeOrder(
                customer(), restaurant, List.of("Meal", "Drink"));

        assertEquals(21.0, order.getTotalAmount());
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
    }

    @Test
    void menuOverloadKeepsTheSameFeeAndAssignmentBehavior() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner(), createPartner("P2")),
                timeProvider, new FlatRateFee());
        Restaurant menuRestaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true,
                Map.of("Meal", 20.0));

        Order explicitTotal = service.placeOrder(
                customer(), restaurant(), List.of("Meal"), 20.0);
        Order fromMenu = service.placeOrder(
                customer(), menuRestaurant, List.of("Meal"));

        assertEquals(OrderStatus.ASSIGNED, explicitTotal.getStatus());
        assertEquals(OrderStatus.ASSIGNED, fromMenu.getStatus());
        assertEquals(explicitTotal.getFee(), fromMenu.getFee());
        assertEquals(40.0, fromMenu.getFee());
        assertTrue(explicitTotal.getAssignedPartner() != null);
        assertTrue(fromMenu.getAssignedPartner() != null);
    }

    @Test
    void sharedTimeProviderControlsPeakFeeAtHourBoundary() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(
                LocalDateTime.of(2026, 11, 28, 17, 59));
        OrderService service = createService(
                List.of(createPartner(), createPartner("P2")),
                timeProvider, new PeakHourFee());

        Order beforePeak = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        timeProvider.setTime(LocalDateTime.of(2026, 11, 28, 18, 0));
        Order atPeak = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);

        assertEquals(LocalDateTime.of(2026, 11, 28, 17, 59),
                beforePeak.getPlacedAt());
        assertEquals(LocalDateTime.of(2026, 11, 28, 18, 0),
                atPeak.getPlacedAt());
        assertEquals(45.0, beforePeak.getFee());
        assertEquals(65.0, atPeak.getFee());
    }

    @Test
    void feeFailureDoesNotRegisterOrder() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryFeeStrategy throwingStrategy =
                (order, distanceKm, now) -> {
                    throw new IllegalStateException("fee unavailable");
                };
        OrderService service = createService(
                List.of(createPartner()), timeProvider, throwingStrategy);

        assertThrows(IllegalStateException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of("Noodles"), 100.0));

        assertTrue(service.getOrdersByStatus(OrderStatus.PLACED).isEmpty());
    }

    @Test
    void noPartnerAvailableKeepsRegisteredOrderPlacedWithFee() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(), timeProvider, new FlatRateFee());

        assertThrows(NoPartnerAvailableException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of("Noodles"), 100.0));

        List<Order> placedOrders = service.getOrdersByStatus(OrderStatus.PLACED);
        assertEquals(1, placedOrders.size());
        assertEquals("ORD-1", placedOrders.get(0).getId());
        assertEquals(40.0, placedOrders.get(0).getFee());
        assertEquals(OrderStatus.PLACED, placedOrders.get(0).getStatus());
    }

    @Test
    void reassignOrderUsesReplacementAndFreesOldPartner() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner previous = createPartner("P1");
        DeliveryPartner replacement = createPartner("P2");
        OrderService service = createService(
                List.of(previous, replacement), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        assertSame(previous, order.getAssignedPartner());

        assertTrue(service.reassignOrder(order.getId()));

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(replacement, order.getAssignedPartner());
        assertTrue(previous.getCurrentOrders().isEmpty());
        assertEquals(List.of(order), replacement.getCurrentOrders());
        assertEquals(PartnerStatus.AVAILABLE, previous.getStatus());
    }

    @Test
    void reassignOrderWithoutReplacementKeepsOldAssignmentForRetry() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner previous = createPartner();
        OrderService service = createService(
                List.of(previous), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        PartnerStatus previousStatus = previous.getStatus();
        List<Order> previousOrders = List.copyOf(previous.getCurrentOrders());

        assertFalse(service.reassignOrder(order.getId()));

        assertEquals(OrderStatus.REASSIGNING, order.getStatus());
        assertSame(previous, order.getAssignedPartner());
        assertEquals(previousOrders, previous.getCurrentOrders());
        assertEquals(previousStatus, previous.getStatus());
    }

    @Test
    void reassignOrderCanRetryAfterAReplacementIsAdded() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner previous = createPartner();
        AllocationService allocationService = allocationService(List.of(previous));
        OrderService service = createService(
                allocationService, timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);

        assertFalse(service.reassignOrder(order.getId()));
        DeliveryPartner replacement = createPartner("P2");
        allocationService.addPartner(replacement);

        assertTrue(service.reassignOrder(order.getId()));

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(replacement, order.getAssignedPartner());
        assertTrue(previous.getCurrentOrders().isEmpty());
    }

    @Test
    void reassignOrderRejectsInvalidStatusesWithoutChanges() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);

        OrderService placedService = createService(
                List.of(), timeProvider, new FlatRateFee());
        Order placed = placeWithoutPartner(placedService, "Placed");
        assertReassignOrderIsRejectedWithoutChanges(placedService, placed);

        DeliveryPartner pickedUpPartner = createPartner();
        OrderService pickedUpService = createService(
                List.of(pickedUpPartner), timeProvider, new FlatRateFee());
        Order pickedUp = pickedUpService.placeOrder(
                customer(), restaurant(), List.of("Picked up"), 100.0);
        pickedUpService.markPickedUp(pickedUp.getId());
        assertReassignOrderIsRejectedWithoutChanges(pickedUpService, pickedUp);

        DeliveryPartner deliveredPartner = createPartner();
        OrderService deliveredService = createService(
                List.of(deliveredPartner), timeProvider, new FlatRateFee());
        Order delivered = deliveredService.placeOrder(
                customer(), restaurant(), List.of("Delivered"), 100.0);
        deliveredService.markPickedUp(delivered.getId());
        deliveredService.markDelivered(delivered.getId());
        assertReassignOrderIsRejectedWithoutChanges(
                deliveredService, delivered);

        DeliveryPartner cancelledPartner = createPartner();
        OrderService cancelledService = createService(
                List.of(cancelledPartner), timeProvider, new FlatRateFee());
        Order cancelled = cancelledService.placeOrder(
                customer(), restaurant(), List.of("Cancelled"), 100.0);
        cancelledService.cancelOrder(cancelled.getId());
        assertReassignOrderIsRejectedWithoutChanges(
                cancelledService, cancelled);
    }

    @Test
    void resumeAssignmentRejectsOrderNotInReassigningState() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);

        assertThrows(InvalidOrderStateException.class,
                () -> service.resumeAssignment(order.getId()));

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(List.of(order), partner.getCurrentOrders());
    }

    @Test
    void resumeAssignmentRejectsOrderHeldByOfflinePartner() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        partner.setStatus(PartnerStatus.OFFLINE);
        order.setStatus(OrderStatus.REASSIGNING);

        assertThrows(InvalidOrderStateException.class,
                () -> service.resumeAssignment(order.getId()));

        assertEquals(OrderStatus.REASSIGNING, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(List.of(order), partner.getCurrentOrders());
    }

    @Test
    void markDelayedTransitionsPickedUpOrder() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        service.markPickedUp(order.getId());

        service.markDelayed(order.getId());

        assertEquals(OrderStatus.DELAYED, order.getStatus());
    }

    @Test
    void markDelayedRejectsNonPickedUpOrderWithoutChanges() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        List<Order> assignedOrders = List.copyOf(partner.getCurrentOrders());

        assertThrows(InvalidOrderStateException.class,
                () -> service.markDelayed(order.getId()));

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(assignedOrders, partner.getCurrentOrders());
    }

    @Test
    void resetExpectedByUsesCurrentTimeAndConfiguredDuration() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        service.setExpectedDeliveryMinutes(20);
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        timeProvider.advanceMinutes(7);

        service.resetExpectedBy(order.getId());

        assertEquals(PLACED_AT.plusMinutes(27), order.getExpectedBy());
    }

    @Test
    void resetExpectedByRejectsEveryNonAssignedStatusWithoutChangingTime() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        LocalDateTime originalExpectedBy = order.getExpectedBy();

        for (OrderStatus status : OrderStatus.values()) {
            if (status == OrderStatus.ASSIGNED) {
                continue;
            }
            order.setStatus(status);

            assertThrows(InvalidOrderStateException.class,
                    () -> service.resetExpectedBy(order.getId()));
            assertEquals(originalExpectedBy, order.getExpectedBy());
        }
    }

    @Test
    void assignPendingOrdersUsesPlacementOrderAndAvailableCapacity() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        AllocationService allocationService = allocationService(List.of());
        OrderService service = createService(
                allocationService, timeProvider, new FlatRateFee());
        Order first = placeWithoutPartner(service, "First");
        Order second = placeWithoutPartner(service, "Second");
        allocationService.addPartner(createPartner(
                "P1", PartnerCategory.BICYCLE));

        assertEquals(1, service.assignPendingOrders());
        assertEquals(OrderStatus.ASSIGNED, first.getStatus());
        assertEquals(OrderStatus.PLACED, second.getStatus());

        allocationService.addPartner(createPartner(
                "P2", PartnerCategory.BICYCLE));
        assertEquals(1, service.assignPendingOrders());
        assertEquals(OrderStatus.ASSIGNED, second.getStatus());
    }

    @Test
    void assignPendingOrdersReturnsZeroWithoutPartnersAndIgnoresNonPlacedOrders() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        AllocationService allocationService = allocationService(List.of());
        OrderService service = createService(
                allocationService, timeProvider, new FlatRateFee());
        Order cancelled = placeWithoutPartner(service, "Cancelled");
        Order pending = placeWithoutPartner(service, "Pending");

        assertEquals(0, service.assignPendingOrders());
        cancelled.setStatus(OrderStatus.CANCELLED);
        allocationService.addPartner(createPartner(
                "P1", PartnerCategory.BICYCLE));

        assertEquals(1, service.assignPendingOrders());
        assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());
        assertEquals(OrderStatus.ASSIGNED, pending.getStatus());
    }

    @Test
    void ordersForPartnerReturnsUnmodifiableSnapshot() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        List<Order> snapshot = service.getOrdersForPartner(partner);

        service.cancelOrder(order.getId());

        assertEquals(List.of(order), snapshot);
        assertTrue(service.getOrdersForPartner(partner).isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.add(order));
    }

    @Test
    void placedOrderCanBeCancelled() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(), timeProvider, new FlatRateFee());
        assertThrows(NoPartnerAvailableException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of("Noodles"), 100.0));
        Order order = service.getOrder("ORD-1");

        service.cancelOrder(order.getId());

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
    }

    @Test
    void assignedOrderCanBeCancelledAndReleasesPartner() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);

        service.cancelOrder(order.getId());

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertNull(order.getAssignedPartner());
        assertTrue(partner.getCurrentOrders().isEmpty());
    }

    @Test
    void reassigningOrderCanBeCancelled() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        order.setStatus(OrderStatus.REASSIGNING);

        service.cancelOrder(order.getId());

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertNull(order.getAssignedPartner());
        assertTrue(partner.getCurrentOrders().isEmpty());
    }

    @Test
    void markPickedUpRequiresAnAssignedPartner() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(), timeProvider, new FlatRateFee());
        assertThrows(NoPartnerAvailableException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of("Noodles"), 100.0));
        Order order = service.getOrder("ORD-1");
        order.setStatus(OrderStatus.ASSIGNED);

        InvalidOrderStateException exception = assertThrows(
                InvalidOrderStateException.class,
                () -> service.markPickedUp(order.getId()));

        assertTrue(exception.getMessage().contains("without an assigned partner"));
        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertNull(order.getAssignedPartner());
    }

    @Test
    void assignedOrderCanBePickedUpAndDelivered() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);

        service.markPickedUp(order.getId());
        assertEquals(OrderStatus.PICKED_UP, order.getStatus());
        timeProvider.advanceMinutes(12);
        service.markDelivered(order.getId());

        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        assertEquals(PLACED_AT.plusMinutes(12), order.getDeliveredAt());
        assertSame(partner, order.getDeliveredBy());
        assertNull(order.getAssignedPartner());
        assertTrue(partner.getCurrentOrders().isEmpty());
    }

    @Test
    void delayedOrderCanBeDelivered() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        order.setStatus(OrderStatus.PICKED_UP);
        order.setStatus(OrderStatus.DELAYED);

        service.markDelivered(order.getId());

        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        assertSame(partner, order.getDeliveredBy());
    }

    @Test
    void illegalCancelAfterPickupLeavesPartnerAndOrderUnchanged() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        service.markPickedUp(order.getId());
        PartnerStatus partnerStatus = partner.getStatus();
        List<Order> partnerOrders = List.copyOf(partner.getCurrentOrders());

        InvalidOrderStateException exception = assertThrows(
                InvalidOrderStateException.class,
                () -> service.cancelOrder(order.getId()));

        assertEquals("Cannot move order ORD-1 from PICKED_UP to CANCELLED",
                exception.getMessage());
        assertEquals(OrderStatus.PICKED_UP, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(partnerOrders, partner.getCurrentOrders());
        assertEquals(partnerStatus, partner.getStatus());
    }

    @Test
    void deliveryBeforePickupIsRejectedWithoutReleasingPartner() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        DeliveryPartner partner = createPartner();
        OrderService service = createService(
                List.of(partner), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);

        assertThrows(InvalidOrderStateException.class,
                () -> service.markDelivered(order.getId()));

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertSame(partner, order.getAssignedPartner());
        assertEquals(List.of(order), partner.getCurrentOrders());
        assertNull(order.getDeliveredAt());
        assertNull(order.getDeliveredBy());
    }

    @Test
    void cancelledOrderCannotBePickedUp() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        service.cancelOrder(order.getId());

        assertThrows(InvalidOrderStateException.class,
                () -> service.markPickedUp(order.getId()));

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertNull(order.getAssignedPartner());
    }

    @Test
    void deliveredOrderCannotBeCancelled() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner()), timeProvider, new FlatRateFee());
        Order order = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        service.markPickedUp(order.getId());
        service.markDelivered(order.getId());

        assertThrows(InvalidOrderStateException.class,
                () -> service.cancelOrder(order.getId()));

        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        assertNull(order.getAssignedPartner());
    }

    @Test
    void unknownOrderIdThrowsOrderNotFoundException() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(), timeProvider, new FlatRateFee());

        assertThrows(OrderNotFoundException.class,
                () -> service.getOrder("ORD-404"));
    }

    @Test
    void ordersByStatusReturnsUnmodifiableSnapshotOfSharedOrders() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(PLACED_AT);
        OrderService service = createService(
                List.of(createPartner(), createPartner("P2")),
                timeProvider, new FlatRateFee());
        Order first = service.placeOrder(
                customer(), restaurant(), List.of("Noodles"), 100.0);
        List<Order> snapshot = service.getOrdersByStatus(OrderStatus.ASSIGNED);
        service.placeOrder(
                customer(), restaurant(), List.of("Tea"), 50.0);

        assertEquals(1, snapshot.size());
        assertSame(first, snapshot.get(0));
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.add(first));
        assertEquals(2,
                service.getOrdersByStatus(OrderStatus.ASSIGNED).size());
    }

    private OrderService createService(List<DeliveryPartner> partners,
                                       FakeTimeProvider timeProvider,
                                       DeliveryFeeStrategy feeStrategy) {
        return createService(allocationService(partners),
                timeProvider, feeStrategy);
    }

    private OrderService createService(AllocationService allocationService,
                                       FakeTimeProvider timeProvider,
                                       DeliveryFeeStrategy feeStrategy) {
        return new OrderService(
                allocationService,
                feeCalculator(feeStrategy, timeProvider),
                timeProvider);
    }

    private AllocationService allocationService(List<DeliveryPartner> partners) {
        return new AllocationService(partners, new NearestPartnerAllocation());
    }

    private DeliveryFeeCalculator feeCalculator(
            DeliveryFeeStrategy strategy, TimeProvider timeProvider) {
        return new DeliveryFeeCalculator(strategy, timeProvider);
    }

    private DeliveryPartner createPartner() {
        return createPartner("P1");
    }

    private DeliveryPartner createPartner(String id) {
        return createPartner(id, PartnerCategory.BIKE);
    }

    private DeliveryPartner createPartner(String id, PartnerCategory category) {
        return new DeliveryPartner(
                id, "Partner " + id, new Location(0.0, 0.0),
                category, PartnerStatus.AVAILABLE, 4.5);
    }

    private Order placeWithoutPartner(OrderService service, String item) {
        assertThrows(NoPartnerAvailableException.class,
                () -> service.placeOrder(
                        customer(), restaurant(), List.of(item), 100.0));
        List<Order> placedOrders = service.getOrdersByStatus(OrderStatus.PLACED);
        return placedOrders.get(placedOrders.size() - 1);
    }

    private void assertReassignOrderIsRejectedWithoutChanges(
            OrderService service, Order order) {
        OrderStatus originalStatus = order.getStatus();
        DeliveryPartner originalPartner = order.getAssignedPartner();
        List<Order> originalPartnerOrders = originalPartner == null
                ? List.of()
                : List.copyOf(originalPartner.getCurrentOrders());
        PartnerStatus originalPartnerStatus = originalPartner == null
                ? null
                : originalPartner.getStatus();

        assertThrows(InvalidOrderStateException.class,
                () -> service.reassignOrder(order.getId()));

        assertEquals(originalStatus, order.getStatus());
        assertSame(originalPartner, order.getAssignedPartner());
        if (originalPartner != null) {
            assertEquals(originalPartnerOrders,
                    originalPartner.getCurrentOrders());
            assertEquals(originalPartnerStatus, originalPartner.getStatus());
        }
    }

    private Customer customer() {
        return new Customer("C1", "Customer", new Location(3.0, 4.0));
    }

    private Restaurant restaurant() {
        return new Restaurant("R1", "Restaurant",
                new Location(0.0, 0.0), true);
    }
}
