package com.gather.backend.catalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import models.Location;
import models.Restaurant;
import org.springframework.stereotype.Component;

@Component
public class DemoRestaurantCatalog {
    private static final Set<String> DEFAULT_MENU_ITEM_IDS = Set.of(
            "MENU-PIZZA-MARGHERITA",
            "MENU-PIZZA-GARLIC-BREAD",
            "MENU-BURGER-VEG-BURGER",
            "MENU-BURGER-FRENCH-FRIES",
            "MENU-SPICE-PANEER-BIRYANI",
            "MENU-SPICE-BUTTER-NAAN",
            "MENU-SUSHI-CALIFORNIA-ROLL",
            "MENU-SUSHI-MISO-SOUP",
            "MENU-SWEET-CHOCOLATE-CAKE",
            "MENU-SWEET-ICE-CREAM");
    private final Map<String, SeededRestaurant> restaurants =
            new LinkedHashMap<>();
    private final Map<String, String> owners = new LinkedHashMap<>();

    public DemoRestaurantCatalog() {
        Map<String, SeededRestaurant> seeded = new LinkedHashMap<>();
        add(seeded, "R-PIZZA", "Pizza House", 0.0, 0.0,
                item("MENU-PIZZA-MARGHERITA", "Margherita Pizza", 350.0, true),
                item("MENU-PIZZA-GARLIC-BREAD", "Garlic Bread", 150.0, true));
        add(seeded, "R-BURGER", "Burger King", 5.0, 0.0,
                item("MENU-BURGER-VEG-BURGER", "Veg Burger", 240.0, true),
                item("MENU-BURGER-FRENCH-FRIES", "French Fries", 110.0, true));
        add(seeded, "R-SPICE", "Spice Garden", 0.0, 5.0,
                item("MENU-SPICE-PANEER-BIRYANI", "Paneer Biryani", 400.0, true),
                item("MENU-SPICE-BUTTER-NAAN", "Butter Naan", 60.0, true));
        add(seeded, "R-SUSHI", "Sushi World", 5.0, 5.0,
                item("MENU-SUSHI-CALIFORNIA-ROLL", "California Roll", 380.0, true),
                item("MENU-SUSHI-MISO-SOUP", "Miso Soup", 120.0, true));
        add(seeded, "R-SWEET", "Sweet Treats", 10.0, 0.0,
                item("MENU-SWEET-CHOCOLATE-CAKE", "Chocolate Cake", 550.0, true),
                item("MENU-SWEET-ICE-CREAM", "Ice Cream", 200.0, true));
        restaurants.putAll(seeded);
        owners.put("R-BURGER", "restaurant@gather.test");
    }

    public List<Restaurant> findAll() {
        return Collections.unmodifiableList(restaurants.values().stream()
                .map(SeededRestaurant::restaurant)
                .toList());
    }

    public List<SeededRestaurant> findAllSeeded() {
        return List.copyOf(restaurants.values());
    }

    public SeededRestaurant findById(String restaurantId) {
        SeededRestaurant restaurant = restaurants.get(
                Objects.requireNonNull(
                        restaurantId, "restaurantId cannot be null"));
        if (restaurant == null) {
            throw new RestaurantNotFoundException(restaurantId);
        }
        return restaurant;
    }

    public String ownerOf(String restaurantId) {
        findById(restaurantId);
        return owners.get(restaurantId);
    }

    public SeededRestaurant create(
            String ownerEmail,
            String name,
            double x,
            double y,
            boolean open) {
        String id = "R-" + UUID.randomUUID().toString().substring(0, 8);
        Restaurant restaurant = new Restaurant(
                id, name, new Location(x, y), open, Map.of());
        SeededRestaurant seeded = new SeededRestaurant(restaurant, List.of());
        restaurants.put(id, seeded);
        owners.put(id, ownerEmail);
        return seeded;
    }

    public SeededRestaurant update(
            String restaurantId,
            String name,
            double x,
            double y,
            boolean open) {
        SeededRestaurant current = findById(restaurantId);
        Map<String, Double> menu = new LinkedHashMap<>();
        current.menuItems().forEach(item -> menu.put(item.name(), item.price()));
        Restaurant updated = new Restaurant(
                restaurantId, name, new Location(x, y), open, menu);
        SeededRestaurant result = new SeededRestaurant(
                updated, current.menuItems());
        restaurants.put(restaurantId, result);
        return result;
    }

    public void delete(String restaurantId) {
        findById(restaurantId);
        restaurants.remove(restaurantId);
        owners.remove(restaurantId);
    }

    public SeededMenuItem addMenuItem(
            String restaurantId,
            String name,
            double price,
            boolean available) {
        SeededRestaurant current = findById(restaurantId);
        if (current.menuItems().stream()
                .anyMatch(item -> item.name().equalsIgnoreCase(name))) {
            throw new IllegalArgumentException(
                    "A menu item with this name already exists");
        }
        SeededMenuItem item = item(
                "MENU-" + UUID.randomUUID().toString().substring(0, 12),
                name, price, available);
        List<SeededMenuItem> updatedItems =
                new ArrayList<>(current.menuItems());
        updatedItems.add(item);
        replaceMenu(restaurantId, current.restaurant(), updatedItems);
        return item;
    }

    public SeededMenuItem updateMenuItem(
            String restaurantId,
            String itemId,
            String name,
            double price,
            boolean available) {
        SeededRestaurant current = findById(restaurantId);
        List<SeededMenuItem> updatedItems = new ArrayList<>();
        SeededMenuItem updated = null;
        for (SeededMenuItem item : current.menuItems()) {
            if (item.id().equals(itemId)) {
                updated = new SeededMenuItem(
                        itemId, name, price, available);
                updatedItems.add(updated);
            } else {
                updatedItems.add(item);
            }
        }
        if (updated == null) {
            throw new MenuItemNotFoundException(itemId);
        }
        if (updatedItems.stream().filter(item ->
                item.name().equalsIgnoreCase(name)).count() > 1) {
            throw new IllegalArgumentException(
                    "A menu item with this name already exists");
        }
        replaceMenu(restaurantId, current.restaurant(), updatedItems);
        return updated;
    }

    public void deleteMenuItem(String restaurantId, String itemId) {
        SeededRestaurant current = findById(restaurantId);
        List<SeededMenuItem> updatedItems = current.menuItems().stream()
                .filter(item -> !item.id().equals(itemId))
                .toList();
        if (updatedItems.size() == current.menuItems().size()) {
            throw new MenuItemNotFoundException(itemId);
        }
        replaceMenu(restaurantId, current.restaurant(), updatedItems);
    }

    public SeededMenuItem findMenuItem(String itemId) {
        return restaurants.values().stream()
                .flatMap(restaurant -> restaurant.menuItems().stream())
                .filter(item -> item.id().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new MenuItemNotFoundException(itemId));
    }

    public String restaurantIdForMenuItem(String itemId) {
        return restaurants.values().stream()
                .filter(restaurant -> restaurant.menuItems().stream()
                        .anyMatch(item -> item.id().equals(itemId)))
                .map(restaurant -> restaurant.restaurant().getId())
                .findFirst()
                .orElseThrow(() -> new MenuItemNotFoundException(itemId));
    }

    public void restore(List<RestaurantState> states) {
        Objects.requireNonNull(states, "states cannot be null");
        restaurants.clear();
        owners.clear();
        for (RestaurantState state : states) {
            Map<String, Double> menu = new LinkedHashMap<>();
            state.menuItems().forEach(item -> menu.put(
                    item.name(), item.price()));
            Restaurant restaurant = new Restaurant(
                    state.id(), state.name(),
                    new Location(state.x(), state.y()),
                    state.open(), menu);
            restaurants.put(state.id(), new SeededRestaurant(
                    restaurant, List.copyOf(state.menuItems())));
            if (state.ownerEmail() != null) {
                owners.put(state.id(), state.ownerEmail());
            }
        }
    }

    public void enableDefaultMenuItems() {
        for (String itemId : DEFAULT_MENU_ITEM_IDS) {
            SeededRestaurant current = restaurants.values().stream()
                    .filter(restaurant -> restaurant.menuItems().stream()
                            .anyMatch(item -> item.id().equals(itemId)))
                    .findFirst()
                    .orElse(null);
            if (current == null) {
                continue;
            }
            String restaurantId = current.restaurant().getId();
            List<SeededMenuItem> updatedItems = current.menuItems().stream()
                    .map(item -> item.id().equals(itemId)
                            ? new SeededMenuItem(
                                    item.id(), item.name(), item.price(), true)
                            : item)
                    .toList();
            replaceMenu(restaurantId, current.restaurant(), updatedItems);
        }
    }

    public List<RestaurantState> snapshot() {
        return restaurants.values().stream()
                .map(seeded -> new RestaurantState(
                        seeded.restaurant().getId(),
                        seeded.restaurant().getName(),
                        seeded.restaurant().getLocation().getX(),
                        seeded.restaurant().getLocation().getY(),
                        seeded.restaurant().isOpen(),
                        seeded.menuItems(),
                        owners.get(seeded.restaurant().getId())))
                .toList();
    }

    private void replaceMenu(
            String restaurantId,
            Restaurant restaurant,
            List<SeededMenuItem> menuItems) {
        Map<String, Double> menu = new LinkedHashMap<>();
        menuItems.forEach(item -> menu.put(item.name(), item.price()));
        Restaurant updated = new Restaurant(
                restaurantId, restaurant.getName(), restaurant.getLocation(),
                restaurant.isOpen(), menu);
        restaurants.put(restaurantId, new SeededRestaurant(
                updated, List.copyOf(menuItems)));
    }

    private static void add(
            Map<String, SeededRestaurant> restaurants,
            String id,
            String name,
            double x,
            double y,
            SeededMenuItem... items) {
        Map<String, Double> domainMenu = new LinkedHashMap<>();
        List<SeededMenuItem> menuItems = new ArrayList<>();
        for (SeededMenuItem item : items) {
            domainMenu.put(item.name(), item.price());
            menuItems.add(item);
        }

        Restaurant restaurant = new Restaurant(
                id, name, new Location(x, y), true, domainMenu);
        restaurants.put(id, new SeededRestaurant(
                restaurant, List.copyOf(menuItems)));
    }

    private static SeededMenuItem item(
            String id, String name, double price, boolean available) {
        return new SeededMenuItem(id, name, price, available);
    }

    public record SeededMenuItem(
            String id,
            String name,
            double price,
            boolean available) {
    }

    public record SeededRestaurant(
            Restaurant restaurant,
            List<SeededMenuItem> menuItems) {
    }

    public record RestaurantState(
            String id,
            String name,
            double x,
            double y,
            boolean open,
            List<SeededMenuItem> menuItems,
            String ownerEmail) {
    }
}
