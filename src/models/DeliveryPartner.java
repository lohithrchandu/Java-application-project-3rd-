package models;

import enums.PartnerStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Represents a delivery partner and the orders currently assigned to them.
 */
public class DeliveryPartner {
    private final String id;
    private final String name;
    private final Location location;
    private final PartnerCategory category;
    private PartnerStatus status;
    private final List<Order> currentOrders = new ArrayList<>();
    private final double rating;

    /**
     * Creates a delivery partner.
     *
     * @param id the partner id
     * @param name the partner name
     * @param location the partner location
     * @param category the partner category
     * @param status the partner status
     * @param rating the partner rating
     * @throws NullPointerException if id, name, location, category, or status is {@code null}
     * @throws IllegalArgumentException if rating is not finite
     */
    public DeliveryPartner(String id, String name, Location location,
                           PartnerCategory category, PartnerStatus status, double rating) {
        this.id = Objects.requireNonNull(id, "id cannot be null");
        this.name = Objects.requireNonNull(name, "name cannot be null");
        this.location = Objects.requireNonNull(
                location, "location cannot be null");
        this.category = Objects.requireNonNull(
                category, "category cannot be null");
        this.status = Objects.requireNonNull(status, "status cannot be null");
        if (!Double.isFinite(rating)) {
            throw new IllegalArgumentException("rating must be finite");
        }
        this.rating = rating;
    }

    /**
     * Gets the partner id.
     *
     * @return the partner id
     */
    public String getId() {
        return id;
    }

    /**
     * Gets the partner name.
     *
     * @return the partner name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the partner location.
     *
     * @return the partner location
     */
    public Location getLocation() {
        return location;
    }

    /**
     * Gets the partner category.
     *
     * @return the partner category
     */
    public PartnerCategory getCategory() {
        return category;
    }

    /**
     * Gets the partner status.
     *
     * @return the partner status
     */
    public PartnerStatus getStatus() {
        return status;
    }

    /**
     * Sets the partner status.
     *
     * @param status the partner status
     * @throws NullPointerException if status is {@code null}
     */
    public void setStatus(PartnerStatus status) {
        this.status = Objects.requireNonNull(status, "status cannot be null");
    }

    /**
     * Gets the current orders.
     *
     * @return an unmodifiable view of the current orders
     */
    public List<Order> getCurrentOrders() {
        return Collections.unmodifiableList(currentOrders);
    }

    /**
     * Adds an order.
     *
     * @param order the order
     * @throws NullPointerException if order is {@code null}
     * @throws IllegalArgumentException if the order is already assigned to this partner
     */
    public void addOrder(Order order) {
        Objects.requireNonNull(order, "order cannot be null");
        if (currentOrders.contains(order)) {
            throw new IllegalArgumentException(
                    "order is already assigned to this partner");
        }
        currentOrders.add(order);
    }

    /**
     * Removes an order.
     *
     * @param order the order
     * @throws NullPointerException if order is {@code null}
     */
    public void removeOrder(Order order) {
        currentOrders.remove(Objects.requireNonNull(
                order, "order cannot be null"));
    }

    /**
     * Gets the partner rating.
     *
     * @return the partner rating
     */
    public double getRating() {
        return rating;
    }
}
