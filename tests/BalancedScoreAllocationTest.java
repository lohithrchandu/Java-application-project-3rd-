package allocation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

class BalancedScoreAllocationTest {
    private static final AtomicInteger ORDER_IDS = new AtomicInteger();

    @Test
    void balancedWinnerCanDifferFromNearestWinner() {
        Order order = createOrder();
        DeliveryPartner closest = createPartner(
                "P1", 1.0, 0.0, PartnerCategory.BICYCLE, 0.0,
                PartnerCategory.BICYCLE.getMaxCapacity());
        DeliveryPartner farther = createPartner(
                "P2", 10.0, 0.0, PartnerCategory.PREMIUM, 5.0, 0);
        List<DeliveryPartner> candidates = List.of(closest, farther);

        assertEquals(closest,
                new NearestPartnerAllocation().allocate(order, candidates).orElseThrow());
        assertEquals(farther,
                new BalancedScoreAllocation().allocate(order, candidates).orElseThrow());
    }

    @Test
    void balancedWinnerCanDifferFromCapacityBasedWinner() {
        Order order = createOrder();
        DeliveryPartner moreFreeCapacity = createPartner(
                "P1", 10.0, 0.0, PartnerCategory.PREMIUM, 0.0, 0);
        DeliveryPartner closerAndHigherRated = createPartner(
                "P2", 0.5, 0.0, PartnerCategory.BIKE, 5.0, 1);
        List<DeliveryPartner> candidates =
                List.of(moreFreeCapacity, closerAndHigherRated);

        assertEquals(moreFreeCapacity,
                new CapacityBasedAllocation()
                        .allocate(order, candidates).orElseThrow());
        assertEquals(closerAndHigherRated,
                new BalancedScoreAllocation()
                        .allocate(order, candidates).orElseThrow());
    }

    @Test
    void singleCandidateIsSelected() {
        Order order = createOrder();
        DeliveryPartner onlyPartner = createPartner(
                "P1", 2.0, 0.0, PartnerCategory.BIKE, 4.5, 0);

        assertEquals(onlyPartner, new BalancedScoreAllocation()
                .allocate(order, List.of(onlyPartner)).orElseThrow());
    }

    @Test
    void emptyCandidateListReturnsEmpty() {
        assertFalse(new BalancedScoreAllocation()
                .allocate(createOrder(), Collections.emptyList()).isPresent());
    }

    @Test
    void nullOrderOrCandidateListIsRejected() {
        BalancedScoreAllocation strategy = new BalancedScoreAllocation();
        Order order = createOrder();

        assertThrows(NullPointerException.class,
                () -> strategy.allocate(null, Collections.emptyList()));
        assertThrows(NullPointerException.class,
                () -> strategy.allocate(order, null));
    }

    @Test
    void nullCandidateIsRejected() {
        assertThrows(NullPointerException.class,
                () -> new BalancedScoreAllocation()
                        .allocate(createOrder(), java.util.Arrays.asList(
                                (DeliveryPartner) null)));
    }

    @Test
    void allocationDoesNotMutateOrderPartnersOrCandidateList() {
        Order order = createOrder();
        DeliveryPartner partner = createPartner(
                "P1", 1.0, 0.0, PartnerCategory.BIKE, 4.5, 0);
        List<DeliveryPartner> candidates = new ArrayList<>(List.of(partner));
        OrderStatus originalOrderStatus = order.getStatus();
        PartnerStatus originalPartnerStatus = partner.getStatus();
        List<Order> originalPartnerOrders =
                new ArrayList<>(partner.getCurrentOrders());

        new BalancedScoreAllocation().allocate(order, candidates);

        assertEquals(originalOrderStatus, order.getStatus());
        assertNull(order.getAssignedPartner());
        assertEquals(originalPartnerStatus, partner.getStatus());
        assertEquals(originalPartnerOrders, partner.getCurrentOrders());
        assertEquals(List.of(partner), candidates);
    }

    @Test
    void equalCandidatesFallBackToLowerPartnerId() {
        Order order = createOrder();
        DeliveryPartner idTwo = createPartner(
                "P2", 1.0, 0.0, PartnerCategory.BIKE, 4.5, 0);
        DeliveryPartner idOne = createPartner(
                "P1", 1.0, 0.0, PartnerCategory.BIKE, 4.5, 0);

        assertEquals(idOne, new BalancedScoreAllocation()
                .allocate(order, List.of(idTwo, idOne)).orElseThrow());
    }

    @Test
    void zeroDistancesProduceFiniteComparableScores() {
        Order order = createOrder();
        DeliveryPartner loaded = createPartner(
                "P1", 0.0, 0.0, PartnerCategory.BIKE, 4.5, 1);
        DeliveryPartner free = createPartner(
                "P2", 0.0, 0.0, PartnerCategory.BIKE, 4.5, 0);

        assertEquals(free, new BalancedScoreAllocation()
                .allocate(order, List.of(loaded, free)).orElseThrow());
    }

    @Test
    void negativeRatingsProduceFiniteComparableScores() {
        Order order = createOrder();
        DeliveryPartner loaded = createPartner(
                "P1", 0.0, 0.0, PartnerCategory.BIKE, -1.0, 1);
        DeliveryPartner free = createPartner(
                "P2", 0.0, 0.0, PartnerCategory.BIKE, -5.0, 0);

        assertEquals(free, new BalancedScoreAllocation()
                .allocate(order, List.of(loaded, free)).orElseThrow());
    }

    @Test
    void allZeroRatingsProduceFiniteComparableScores() {
        Order order = createOrder();
        DeliveryPartner loaded = createPartner(
                "P1", 0.0, 0.0, PartnerCategory.BIKE, 0.0, 1);
        DeliveryPartner free = createPartner(
                "P2", 0.0, 0.0, PartnerCategory.BIKE, 0.0, 0);

        assertEquals(free, new BalancedScoreAllocation()
                .allocate(order, List.of(loaded, free)).orElseThrow());
    }

    @Test
    void zeroDistanceCandidateAndZeroMaximumRatingRemainFinite() {
        Order order = createOrder();
        DeliveryPartner atRestaurant = createPartner(
                "P1", 0.0, 0.0, PartnerCategory.BIKE, 0.0, 0);
        DeliveryPartner farther = createPartner(
                "P2", 2.0, 0.0, PartnerCategory.BIKE, 0.0, 0);

        assertEquals(atRestaurant, new BalancedScoreAllocation()
                .allocate(order, List.of(atRestaurant, farther)).orElseThrow());
    }

    private Order createOrder() {
        int id = ORDER_IDS.incrementAndGet();
        Customer customer = new Customer(
                "C" + id, "Customer", new Location(1.0, 1.0));
        Restaurant restaurant = new Restaurant(
                "R" + id, "Restaurant", new Location(0.0, 0.0), true);
        return new Order("O" + id, customer, restaurant, List.of(), 100.0);
    }

    private DeliveryPartner createPartner(
            String id, double x, double y, PartnerCategory category,
            double rating, int occupiedOrders) {
        DeliveryPartner partner = new DeliveryPartner(
                id, "Partner " + id, new Location(x, y), category,
                PartnerStatus.AVAILABLE, rating);
        for (int i = 0; i < occupiedOrders; i++) {
            partner.addOrder(createOrder());
        }
        return partner;
    }
}
