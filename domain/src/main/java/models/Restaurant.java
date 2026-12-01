package models;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Represents a restaurant that prepares customer orders.
 */
public class Restaurant {
    private final String id;
    private final String name;
    private final Location location;
    private final boolean open;
    private final Map<String, Double> menu;

    /**
     * Creates a restaurant.
     *
     * @param id the restaurant id
     * @param name the restaurant name
     * @param location the restaurant location
     * @param open whether the restaurant is open
     * @throws NullPointerException if id, name, or location is {@code null}
     */
    public Restaurant(String id, String name, Location location, boolean open) {
        this(id, name, location, open, Collections.emptyMap());
    }

    /**
     * Creates a restaurant with a menu.
     *
     * @param id the restaurant id
     * @param name the restaurant name
     * @param location the restaurant location
     * @param open whether the restaurant is open
     * @param menu item names and their prices
     * @throws NullPointerException if id, name, location, menu, an item name,
     *         or a price is {@code null}
     * @throws IllegalArgumentException if an item name is blank or a price is
     *         negative or not finite
     */
    public Restaurant(String id, String name, Location location, boolean open,
                      Map<String, Double> menu) {
        this.id = Objects.requireNonNull(id, "id cannot be null");
        this.name = Objects.requireNonNull(name, "name cannot be null");
        this.location = Objects.requireNonNull(
                location, "location cannot be null");
        this.open = open;

        Map<String, Double> menuCopy = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry
                : Objects.requireNonNull(menu, "menu cannot be null").entrySet()) {
            String itemName = Objects.requireNonNull(
                    entry.getKey(), "menu item name cannot be null");
            if (itemName.isBlank()) {
                throw new IllegalArgumentException(
                        "menu item name cannot be blank");
            }
            Double price = Objects.requireNonNull(
                    entry.getValue(), "menu item price cannot be null");
            if (!Double.isFinite(price) || price < 0) {
                throw new IllegalArgumentException(
                        "menu item price must be finite and non-negative");
            }
            menuCopy.put(itemName, price);
        }
        this.menu = Collections.unmodifiableMap(menuCopy);
    }

    /**
     * Gets the restaurant id.
     *
     * @return the restaurant id
     */
    public String getId() {
        return id;
    }

    /**
     * Gets the restaurant name.
     *
     * @return the restaurant name
     */
    public String getName() {
        return name;
    }

    /**
     * Gets the restaurant location.
     *
     * @return the restaurant location
     */
    public Location getLocation() {
        return location;
    }

    /**
     * Returns whether the restaurant is open.
     *
     * @return true if the restaurant is open
     */
    public boolean isOpen() {
        return open;
    }

    /**
     * Gets the restaurant menu.
     *
     * @return an unmodifiable snapshot of menu item prices
     */
    public Map<String, Double> getMenu() {
        return menu;
    }
}
