package models;

import java.util.Objects;

/**
 * Represents a customer placing food delivery orders.
 */
public class Customer {
    private final String id;
    private final String name;
    private final Location location;

    /**
     * Creates a customer.
     *
     * @param id the customer id
     * @param name the customer name
     * @param location the customer location
     * @throws NullPointerException if id, name, or location is {@code null}
     */
    public Customer(String id, String name, Location location) {
        this.id = Objects.requireNonNull(id, "id cannot be null");
        this.name = Objects.requireNonNull(name, "name cannot be null");
        this.location = Objects.requireNonNull(
                location, "location cannot be null");
    }

    /**
     * Gets the customer id.
     *
     * @return the customer id
     */
    public String getId() {
        return id;
    }

    /**
     * Gets the customer name.
     *
     * @return the customer name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the customer location.
     *
     * @return the customer location
     */
    public Location getLocation() {
        return location;
    }
}
