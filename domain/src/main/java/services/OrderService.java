package services;

import enums.OrderStatus;
import enums.PartnerStatus;
import exceptions.InvalidOrderStateException;
import exceptions.NoPartnerAvailableException;
import exceptions.OrderNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import models.Customer;
import models.DeliveryPartner;
import models.Order;
import models.Restaurant;
import utils.DistanceCalculator;
import utils.TimeProvider;

/**
 * Coordinates order placement, delivery lifecycle transitions, and lookup.
 *
 * <p>Orders returned by this service are shared references to the registered
 * {@link Order} objects. The lists returned by {@link #getOrdersByStatus}
 * are unmodifiable snapshots, but the orders within them are not copies.</p>
 *
 * <p>{@link DeliveryFeeCalculator} keeps its own {@link TimeProvider}. Supply
 * the same {@code TimeProvider} instance to both services so order timestamps
 * and time-sensitive fees, such as peak-hour fees, agree.</p>
 */
public class OrderService {
    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS;

    static {
        EnumMap<OrderStatus, Set<OrderStatus>> allowed =
                new EnumMap<>(OrderStatus.class);
        allowed.put(OrderStatus.PLACED, Collections.unmodifiableSet(
                EnumSet.of(OrderStatus.ASSIGNED, OrderStatus.CANCELLED)));
        allowed.put(OrderStatus.ASSIGNED, Collections.unmodifiableSet(
                EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.CANCELLED,
                        OrderStatus.REASSIGNING)));
        allowed.put(OrderStatus.REASSIGNING, Collections.unmodifiableSet(
                EnumSet.of(OrderStatus.ASSIGNED, OrderStatus.CANCELLED)));
        allowed.put(OrderStatus.PICKED_UP, Collections.unmodifiableSet(
                EnumSet.of(OrderStatus.DELIVERED, OrderStatus.DELAYED)));
        allowed.put(OrderStatus.DELAYED, Collections.unmodifiableSet(
                EnumSet.of(OrderStatus.DELIVERED)));
        allowed.put(OrderStatus.DELIVERED, Collections.emptySet());
        allowed.put(OrderStatus.CANCELLED, Collections.emptySet());
        ALLOWED_TRANSITIONS = Collections.unmodifiableMap(allowed);
    }

    private final AllocationService allocationService;
    private final DeliveryFeeCalculator deliveryFeeCalculator;
    private final TimeProvider timeProvider;
    private final Map<String, Order> orders = new LinkedHashMap<>();
    private int nextOrderNumber = 1;
    private int expectedDeliveryMinutes = 45;

    /**
     * Creates an order service.
     *
     * @param allocationService the service that assigns delivery partners
     * @param deliveryFeeCalculator the calculator used to price delivery
     * @param timeProvider the source of order lifecycle timestamps
     * @throws NullPointerException if any dependency is {@code null}
     */
    public OrderService(AllocationService allocationService,
                        DeliveryFeeCalculator deliveryFeeCalculator,
                        TimeProvider timeProvider) {
        this.allocationService = Objects.requireNonNull(
                allocationService, "allocationService cannot be null");
        this.deliveryFeeCalculator = Objects.requireNonNull(
                deliveryFeeCalculator, "deliveryFeeCalculator cannot be null");
        this.timeProvider = Objects.requireNonNull(
                timeProvider, "timeProvider cannot be null");
    }

    /**
     * Sets the expected delivery duration used for future orders.
     *
     * @param minutes the expected duration in minutes, which must be
     *        non-negative
     * @throws IllegalArgumentException if minutes is negative
     */
    public void setExpectedDeliveryMinutes(int minutes) {
        if (minutes < 0) {
            throw new IllegalArgumentException(
                    "expected delivery minutes cannot be negative");
        }
        expectedDeliveryMinutes = minutes;
    }

    /**
     * Gets the expected delivery duration used for future orders.
     *
     * @return the expected duration in minutes
     */
    public int getExpectedDeliveryMinutes() {
        return expectedDeliveryMinutes;
    }

    /**
     * Places an order using the prices in the restaurant's menu.
     *
     * @param customer the customer placing the order
     * @param restaurant the restaurant preparing the order
     * @param items the items ordered
     * @return the registered order
     * @throws NullPointerException if customer, restaurant, items, or an item
     *         is {@code null}
     * @throws IllegalArgumentException if items is empty or an item is not on
     *         the menu
     * @throws IllegalStateException if the restaurant is closed
     */
    public Order placeOrder(Customer customer, Restaurant restaurant,
                            List<String> items) {
        List<String> itemCopy = validateAndCopyItems(
                customer, restaurant, items);

        BigDecimal totalAmount = BigDecimal.ZERO;
        for (String item : itemCopy) {
            Double itemPrice = restaurant.getMenu().get(item);
            if (itemPrice == null) {
                throw new IllegalArgumentException(
                        "Item is not on the restaurant menu: " + item);
            }
            totalAmount = totalAmount.add(BigDecimal.valueOf(itemPrice));
        }

        double roundedTotal = totalAmount
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
        return placeOrder(customer, restaurant, itemCopy, roundedTotal);
    }

    /**
     * Places an order, records its fee and times, and requests a partner.
     *
     * @param customer the customer placing the order
     * @param restaurant the restaurant preparing the order
     * @param items the items ordered
     * @param totalAmount the order total
     * @return the registered order
     * @throws NullPointerException if customer, restaurant, or items is
     *         {@code null}, or if an item is {@code null}
     * @throws IllegalArgumentException if items is empty or totalAmount is
     *         invalid
     * @throws IllegalStateException if the restaurant is closed
     * @throws exceptions.NoPartnerAvailableException if no partner is
     *         available; the order remains registered as {@code PLACED}
     */
    public Order placeOrder(Customer customer, Restaurant restaurant,
                            List<String> items, double totalAmount) {
        List<String> itemCopy = validateAndCopyItems(
                customer, restaurant, items);

        String orderId = "ORD-" + nextOrderNumber;
        Order order = new Order(
                orderId, customer, restaurant, itemCopy, totalAmount);
        LocalDateTime placedAt = timeProvider.now();
        order.setPlacedAt(placedAt);
        order.setExpectedBy(placedAt.plusMinutes(expectedDeliveryMinutes));

        double distanceKm = DistanceCalculator.distance(
                restaurant.getLocation(), customer.getLocation());
        double fee = deliveryFeeCalculator.calculate(order, distanceKm);
        order.setFee(fee);

        orders.put(orderId, order);
        nextOrderNumber++;
        transition(order, OrderStatus.ASSIGNED,
                () -> allocationService.assign(order));
        return order;
    }

    /**
     * Places an order and leaves it in {@code PLACED} if no partner is
     * currently eligible. This is useful for API flows that must confirm a
     * paid order even while partner assignment is pending.
     *
     * @param customer the customer placing the order
     * @param restaurant the restaurant preparing the order
     * @param items the items ordered
     * @param totalAmount the order total
     * @return the registered order, assigned or waiting for a partner
     */
    public Order placeOrderWaitingForPartner(
            Customer customer,
            Restaurant restaurant,
            List<String> items,
            double totalAmount) {
        int orderNumber = nextOrderNumber;
        try {
            return placeOrder(customer, restaurant, items, totalAmount);
        } catch (NoPartnerAvailableException exception) {
            return findOrder("ORD-" + orderNumber);
        }
    }

    /**
     * Restores a previously persisted order without applying a new lifecycle
     * transition or allocating another partner.
     *
     * @param order the order to restore
     * @throws IllegalArgumentException if the id is already registered
     */
    public void restoreOrder(Order order) {
        Objects.requireNonNull(order, "order cannot be null");
        if (orders.putIfAbsent(order.getId(), order) != null) {
            throw new IllegalArgumentException(
                    "Order id is already registered: " + order.getId());
        }
        String prefix = "ORD-";
        if (order.getId().startsWith(prefix)) {
            try {
                nextOrderNumber = Math.max(nextOrderNumber,
                        Integer.parseInt(order.getId().substring(prefix.length()))
                                + 1);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(
                        "Invalid restored order id: " + order.getId(),
                        exception);
            }
        }
    }

    private List<String> validateAndCopyItems(
            Customer customer, Restaurant restaurant, List<String> items) {
        Objects.requireNonNull(customer, "customer cannot be null");
        Objects.requireNonNull(restaurant, "restaurant cannot be null");
        Objects.requireNonNull(items, "items cannot be null");
        if (!restaurant.isOpen()) {
            throw new IllegalStateException(
                    "Restaurant " + restaurant.getName() + " is closed");
        }

        List<String> itemCopy = new ArrayList<>(items);
        if (itemCopy.isEmpty()) {
            throw new IllegalArgumentException("items cannot be empty");
        }
        for (String item : itemCopy) {
            Objects.requireNonNull(item, "items cannot contain null");
        }
        return itemCopy;
    }

    /**
     * Cancels an order when its current status allows cancellation.
     *
     * @param orderId the id of the order to cancel
     * @throws OrderNotFoundException if the id is not registered
     * @throws InvalidOrderStateException if cancellation is not allowed
     */
    public void cancelOrder(String orderId) {
        Order order = findOrder(orderId);
        transition(order, OrderStatus.CANCELLED, () -> {
            if (order.getAssignedPartner() != null) {
                allocationService.release(order);
            }
        });
    }

    /**
     * Marks an assigned order as picked up.
     *
     * @param orderId the id of the order
     * @throws OrderNotFoundException if the id is not registered
     * @throws InvalidOrderStateException if pickup is illegal or no partner is
     *         assigned
     */
    public void markPickedUp(String orderId) {
        Order order = findOrder(orderId);
        transition(order, OrderStatus.PICKED_UP, () -> {
            if (order.getAssignedPartner() == null) {
                throw new InvalidOrderStateException(
                        "Cannot pick up order " + order.getId()
                                + " without an assigned partner");
            }
        });
    }

    /**
     * Marks an order as delivered and releases its assigned partner.
     *
     * @param orderId the id of the order
     * @throws OrderNotFoundException if the id is not registered
     * @throws InvalidOrderStateException if delivery is illegal or no partner
     *         is assigned
     */
    public void markDelivered(String orderId) {
        Order order = findOrder(orderId);
        transition(order, OrderStatus.DELIVERED, () -> {
            DeliveryPartner partner = order.getAssignedPartner();
            if (partner == null) {
                throw new InvalidOrderStateException(
                        "Cannot deliver order " + order.getId()
                                + " without an assigned partner");
            }
            order.setDeliveredAt(timeProvider.now());
            order.setDeliveredBy(partner);
            allocationService.release(order);
        });
    }

    /**
     * Reassigns an assigned or pending-reassignment order.
     *
     * <p>Returns false and leaves the order {@code REASSIGNING} with its
     * previous partner when no replacement is available; the previous partner
     * is excluded from any later retry.</p>
     *
     * @param orderId the id of the order
     * @return {@code true} if a replacement partner was assigned, or
     *         {@code false} otherwise
     * @throws OrderNotFoundException if the id is not registered
     * @throws InvalidOrderStateException if the order is not assigned or
     *         awaiting reassignment
     */
    public boolean reassignOrder(String orderId) {
        Order order = findOrder(orderId);
        if (order.getStatus() == OrderStatus.ASSIGNED) {
            transition(order, OrderStatus.REASSIGNING, () -> { });
        } else if (order.getStatus() != OrderStatus.REASSIGNING) {
            throw new InvalidOrderStateException(
                    "Cannot reassign order " + order.getId()
                            + " from " + order.getStatus());
        }

        try {
            transition(order, OrderStatus.ASSIGNED,
                    () -> allocationService.reassign(order));
            return true;
        } catch (NoPartnerAvailableException exception) {
            return false;
        }
    }

    /**
     * Resumes an order held by a partner who has come back online.
     *
     * @param orderId the id of the order
     * @throws OrderNotFoundException if the id is not registered
     * @throws InvalidOrderStateException if the order is not
     *         {@code REASSIGNING}, has no assigned partner, or its partner is
     *         still offline
     */
    public void resumeAssignment(String orderId) {
        Order order = findOrder(orderId);
        DeliveryPartner partner = order.getAssignedPartner();
        if (order.getStatus() != OrderStatus.REASSIGNING
                || partner == null
                || partner.getStatus() == PartnerStatus.OFFLINE) {
            throw new InvalidOrderStateException(
                    "Cannot resume assignment for order " + order.getId()
                            + " while it is " + order.getStatus()
                            + " or its partner is unavailable");
        }
        transition(order, OrderStatus.ASSIGNED, () -> { });
    }

    /**
     * Marks a picked-up order as delayed.
     *
     * @param orderId the id of the order
     * @throws OrderNotFoundException if the id is not registered
     * @throws InvalidOrderStateException if the order is not {@code PICKED_UP}
     */
    public void markDelayed(String orderId) {
        Order order = findOrder(orderId);
        transition(order, OrderStatus.DELAYED, () -> { });
    }

    /**
     * Resets an assigned order's expected delivery time from the configured
     * duration.
     *
     * @param orderId the id of the order
     * @throws OrderNotFoundException if the id is not registered
     * @throws InvalidOrderStateException if the order is not {@code ASSIGNED}
     */
    public void resetExpectedBy(String orderId) {
        Order order = findOrder(orderId);
        if (order.getStatus() != OrderStatus.ASSIGNED) {
            throw new InvalidOrderStateException(
                    "Cannot reset expected delivery time for order "
                            + order.getId() + " from " + order.getStatus());
        }
        order.setExpectedBy(
                timeProvider.now().plusMinutes(expectedDeliveryMinutes));
    }

    /**
     * Assigns registered placed orders in their original placement order.
     * Orders without an available partner remain {@code PLACED} and do not
     * prevent later orders from being attempted.
     *
     * @return the number of orders assigned
     */
    public int assignPendingOrders() {
        int assignedCount = 0;
        List<Order> pendingOrders = getOrdersByStatus(OrderStatus.PLACED);
        for (Order order : pendingOrders) {
            try {
                transition(order, OrderStatus.ASSIGNED,
                        () -> allocationService.assign(order));
                assignedCount++;
            } catch (NoPartnerAvailableException exception) {
                // Continue so another pending order can use any available partner.
            }
        }
        return assignedCount;
    }

    /**
     * Gets a registered order.
     *
     * <p>The returned order is a shared reference, not a copy.</p>
     *
     * @param orderId the id of the order
     * @return the registered order
     * @throws OrderNotFoundException if the id is not registered
     */
    public Order getOrder(String orderId) {
        return findOrder(orderId);
    }

    /**
     * Gets an unmodifiable snapshot of orders with the requested status.
     *
     * <p>The list is a snapshot, but its elements are shared references to the
     * registered orders, not copies.</p>
     *
     * @param status the status to filter by
     * @return an unmodifiable snapshot of matching orders
     * @throws NullPointerException if status is {@code null}
     */
    public List<Order> getOrdersByStatus(OrderStatus status) {
        Objects.requireNonNull(status, "status cannot be null");
        List<Order> matchingOrders = new ArrayList<>();
        for (Order order : orders.values()) {
            if (order.getStatus() == status) {
                matchingOrders.add(order);
            }
        }
        return Collections.unmodifiableList(matchingOrders);
    }

    /**
     * Gets an unmodifiable snapshot of every registered order.
     *
     * @return an unmodifiable snapshot
     */
    public List<Order> getAllOrders() {
        return Collections.unmodifiableList(
                new ArrayList<>(orders.values()));
    }

    /**
     * Gets an unmodifiable snapshot of registered orders assigned to a partner.
     *
     * <p>The list is a snapshot, but its elements are shared references to the
     * registered orders, not copies.</p>
     *
     * @param partner the partner whose assigned orders are requested
     * @return an unmodifiable snapshot of matching orders
     * @throws NullPointerException if partner is {@code null}
     */
    public List<Order> getOrdersForPartner(DeliveryPartner partner) {
        Objects.requireNonNull(partner, "partner cannot be null");
        List<Order> matchingOrders = new ArrayList<>();
        for (Order order : orders.values()) {
            if (order.getAssignedPartner() == partner) {
                matchingOrders.add(order);
            }
        }
        return Collections.unmodifiableList(matchingOrders);
    }

    private Order findOrder(String orderId) {
        Objects.requireNonNull(orderId, "orderId cannot be null");
        Order order = orders.get(orderId);
        if (order == null) {
            throw new OrderNotFoundException(
                    "Order not found: " + orderId);
        }
        return order;
    }

    private void transition(Order order, OrderStatus nextStatus,
                            Runnable beforeStatusChange) {
        OrderStatus currentStatus = order.getStatus();
        if (!ALLOWED_TRANSITIONS.getOrDefault(
                currentStatus, Collections.emptySet()).contains(nextStatus)) {
            throw new InvalidOrderStateException(
                    "Cannot move order " + order.getId()
                            + " from " + currentStatus + " to " + nextStatus);
        }
        beforeStatusChange.run();
        order.setStatus(nextStatus);
    }
}
