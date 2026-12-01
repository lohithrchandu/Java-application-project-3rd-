package models;

import enums.OrderStatus;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Represents a customer's order and its delivery-related data.
 */
public class Order {
    private final String id;
    private final Customer customer;
    private final Restaurant restaurant;
    private final List<String> items;
    private final double totalAmount;
    private OrderStatus status;
    private DeliveryPartner assignedPartner;
    private DeliveryPartner deliveredBy;
    private double fee;
    private LocalDateTime placedAt;
    private LocalDateTime expectedBy;
    private LocalDateTime deliveredAt;

    /**
     * Creates an order with its required customer, restaurant, items, and total.
     *
     * @param id the order id
     * @param customer the customer who placed the order
     * @param restaurant the restaurant preparing the order
     * @param items the items in the order, or {@code null} for no items
     * @param totalAmount the total amount for the order
     * @throws NullPointerException if id, customer, or restaurant is {@code null}
     * @throws IllegalArgumentException if totalAmount is negative or not finite
     */
    public Order(String id, Customer customer, Restaurant restaurant,
                 List<String> items, double totalAmount) {
        this.id = Objects.requireNonNull(id, "id cannot be null");
        this.customer = Objects.requireNonNull(customer, "customer cannot be null");
        this.restaurant = Objects.requireNonNull(
                restaurant, "restaurant cannot be null");
        if (!Double.isFinite(totalAmount) || totalAmount < 0) {
            throw new IllegalArgumentException(
                    "totalAmount must be finite and non-negative");
        }
        this.items = Collections.unmodifiableList(
                new ArrayList<>(items == null ? Collections.emptyList() : items));
        this.totalAmount = totalAmount;
        this.status = OrderStatus.PLACED;
    }

    /**
     * Gets the order id.
     *
     * @return the order id
     */
    public String getId() {
        return id;
    }

    /**
     * Gets the customer who placed the order.
     *
     * @return the customer
     */
    public Customer getCustomer() {
        return customer;
    }

    /**
     * Gets the restaurant preparing the order.
     *
     * @return the restaurant
     */
    public Restaurant getRestaurant() {
        return restaurant;
    }

    /**
     * Gets the items in the order.
     *
     * @return an unmodifiable list of items
     */
    public List<String> getItems() {
        return items;
    }

    /**
     * Gets the order total.
     *
     * @return the total amount
     */
    public double getTotalAmount() {
        return totalAmount;
    }

    /**
     * Gets the order status.
     *
     * @return the order status
     */
    public OrderStatus getStatus() {
        return status;
    }

    /**
     * Sets the order status.
     *
     * @param status the new status
     * @throws NullPointerException if status is {@code null}
     */
    public void setStatus(OrderStatus status) {
        this.status = Objects.requireNonNull(status, "status cannot be null");
    }

    /**
     * Gets the assigned delivery partner.
     *
     * @return the assigned partner, or {@code null} if none is assigned
     */
    public DeliveryPartner getAssignedPartner() {
        return assignedPartner;
    }

    /**
     * Sets the assigned delivery partner.
     *
     * @param assignedPartner the assigned partner
     */
    public void setAssignedPartner(DeliveryPartner assignedPartner) {
        this.assignedPartner = assignedPartner;
    }

    /**
     * Gets the partner who delivered the order.
     *
     * @return the delivery partner
     */
    public DeliveryPartner getDeliveredBy() {
        return deliveredBy;
    }

    /**
     * Sets the partner who delivered the order.
     *
     * @param deliveredBy the delivery partner
     */
    public void setDeliveredBy(DeliveryPartner deliveredBy) {
        this.deliveredBy = deliveredBy;
    }

    /**
     * Gets the delivery fee.
     *
     * @return the delivery fee
     */
    public double getFee() {
        return fee;
    }

    /**
     * Sets the delivery fee.
     *
     * @param fee the delivery fee
     * @throws IllegalArgumentException if fee is negative or not finite
     */
    public void setFee(double fee) {
        if (!Double.isFinite(fee) || fee < 0) {
            throw new IllegalArgumentException(
                    "fee must be finite and non-negative");
        }
        this.fee = fee;
    }

    /**
     * Gets the time the order was placed.
     *
     * @return the placement time
     */
    public LocalDateTime getPlacedAt() {
        return placedAt;
    }

    /**
     * Sets the time the order was placed.
     *
     * @param placedAt the placement time
     */
    public void setPlacedAt(LocalDateTime placedAt) {
        this.placedAt = placedAt;
    }

    /**
     * Gets the expected delivery time.
     *
     * @return the expected delivery time
     */
    public LocalDateTime getExpectedBy() {
        return expectedBy;
    }

    /**
     * Sets the expected delivery time.
     *
     * @param expectedBy the expected delivery time
     */
    public void setExpectedBy(LocalDateTime expectedBy) {
        this.expectedBy = expectedBy;
    }

    /**
     * Gets the time the order was delivered.
     *
     * @return the delivery time
     */
    public LocalDateTime getDeliveredAt() {
        return deliveredAt;
    }

    /**
     * Sets the time the order was delivered.
     *
     * @param deliveredAt the delivery time
     */
    public void setDeliveredAt(LocalDateTime deliveredAt) {
        this.deliveredAt = deliveredAt;
    }
}
