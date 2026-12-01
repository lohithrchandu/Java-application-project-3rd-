import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import enums.PartnerStatus;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import models.Customer;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import models.PartnerCategory;
import models.Restaurant;
import org.junit.jupiter.api.Test;

class ModelValidationTest {

    @Test
    void locationAcceptsZeroAndNegativeFiniteCoordinates() {
        Location location = new Location(0.0, -4.5);

        assertEquals(0.0, location.getX());
        assertEquals(-4.5, location.getY());
    }

    @Test
    void locationRejectsNonFiniteCoordinates() {
        double[] invalidCoordinates = {
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY
        };

        for (double coordinate : invalidCoordinates) {
            assertThrows(IllegalArgumentException.class,
                    () -> new Location(coordinate, 0.0));
            assertThrows(IllegalArgumentException.class,
                    () -> new Location(0.0, coordinate));
        }
    }

    @Test
    void customerRequiresIdNameAndLocation() {
        Location location = new Location(0.0, 0.0);
        Customer customer = new Customer("C1", "Customer", location);

        assertEquals(location, customer.getLocation());
        assertThrows(NullPointerException.class,
                () -> new Customer(null, "Customer", location));
        assertThrows(NullPointerException.class,
                () -> new Customer("C1", null, location));
        assertThrows(NullPointerException.class,
                () -> new Customer("C1", "Customer", null));
    }

    @Test
    void restaurantRequiresIdNameAndLocation() {
        Location location = new Location(0.0, 0.0);
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", location, true);

        assertEquals(location, restaurant.getLocation());
        assertThrows(NullPointerException.class,
                () -> new Restaurant(null, "Restaurant", location, true));
        assertThrows(NullPointerException.class,
                () -> new Restaurant("R1", null, location, true));
        assertThrows(NullPointerException.class,
                () -> new Restaurant("R1", "Restaurant", null, true));
    }

    @Test
    void fourArgumentRestaurantConstructorHasEmptyMenu() {
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true);

        assertEquals(Map.of(), restaurant.getMenu());
    }

    @Test
    void restaurantMenuIsDefensivelyCopiedAndUnmodifiable() {
        Map<String, Double> menu = new LinkedHashMap<>();
        menu.put("Meal", 12.5);
        menu.put("Water", 0.0);
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true, menu);

        menu.put("Dessert", 4.0);

        assertEquals(Map.of("Meal", 12.5, "Water", 0.0),
                restaurant.getMenu());
        assertThrows(UnsupportedOperationException.class,
                () -> restaurant.getMenu().put("Dessert", 4.0));
    }

    @Test
    void restaurantMenuRejectsInvalidNamesAndPrices() {
        Location location = new Location(0.0, 0.0);
        assertThrows(NullPointerException.class,
                () -> new Restaurant("R1", "Restaurant", location, true, null));

        Map<String, Double> nullName = new HashMap<>();
        nullName.put(null, 1.0);
        assertThrows(NullPointerException.class,
                () -> new Restaurant(
                "R1", "Restaurant", location, true, nullName));
        assertThrows(IllegalArgumentException.class,
                () -> new Restaurant("R1", "Restaurant", location, true,
                Map.of("  ", 1.0)));

        Map<String, Double> nullPrice = new HashMap<>();
        nullPrice.put("Meal", null);
        assertThrows(NullPointerException.class,
                () -> new Restaurant(
                "R1", "Restaurant", location, true, nullPrice));
        assertThrows(IllegalArgumentException.class,
                () -> new Restaurant("R1", "Restaurant", location, true,
                Map.of("Meal", -1.0)));
        assertThrows(IllegalArgumentException.class,
                () -> new Restaurant("R1", "Restaurant", location, true,
                Map.of("Meal", Double.NaN)));
        assertThrows(IllegalArgumentException.class,
                () -> new Restaurant("R1", "Restaurant", location, true,
                Map.of("Meal", Double.POSITIVE_INFINITY)));
        assertThrows(IllegalArgumentException.class,
                () -> new Restaurant("R1", "Restaurant", location, true,
                Map.of("Meal", Double.NEGATIVE_INFINITY)));
    }

    @Test
    void deliveryPartnerRequiresIdNameLocationCategoryAndStatus() {
        Location location = new Location(0.0, 0.0);
        PartnerCategory category = PartnerCategory.BIKE;
        PartnerStatus status = PartnerStatus.AVAILABLE;
        DeliveryPartner partner = new DeliveryPartner(
                "P1", "Partner", location, category, status, 4.8);

        assertEquals("P1", partner.getId());
        assertThrows(NullPointerException.class,
                () -> new DeliveryPartner(
                        null, "Partner", location, category, status, 4.8));
        assertThrows(NullPointerException.class,
                () -> new DeliveryPartner(
                        "P1", null, location, category, status, 4.8));
        assertThrows(NullPointerException.class,
                () -> new DeliveryPartner(
                        "P1", "Partner", null, category, status, 4.8));
        assertThrows(NullPointerException.class,
                () -> new DeliveryPartner(
                        "P1", "Partner", location, null, status, 4.8));
        assertThrows(NullPointerException.class,
                () -> new DeliveryPartner(
                        "P1", "Partner", location, category, null, 4.8));
    }

    @Test
    void deliveryPartnerAcceptsAnyFiniteRating() {
        assertEquals(0.0, createPartnerWithRating(0.0).getRating());
        assertEquals(-2.5, createPartnerWithRating(-2.5).getRating());
        assertEquals(4.5, createPartnerWithRating(4.5).getRating());
    }

    @Test
    void deliveryPartnerRejectsNaNRating() {
        assertThrows(IllegalArgumentException.class,
                () -> createPartnerWithRating(Double.NaN));
    }

    @Test
    void deliveryPartnerRejectsPositiveInfiniteRating() {
        assertThrows(IllegalArgumentException.class,
                () -> createPartnerWithRating(Double.POSITIVE_INFINITY));
    }

    @Test
    void deliveryPartnerRejectsNegativeInfiniteRating() {
        assertThrows(IllegalArgumentException.class,
                () -> createPartnerWithRating(Double.NEGATIVE_INFINITY));
    }

    @Test
    void deliveryPartnerRejectsNullStatusUpdates() {
        DeliveryPartner partner = createPartner();
        partner.setStatus(PartnerStatus.OFFLINE);

        assertEquals(PartnerStatus.OFFLINE, partner.getStatus());
        assertThrows(NullPointerException.class, () -> partner.setStatus(null));
    }

    @Test
    void deliveryPartnerStartsWithEmptyUnmodifiableOrders() {
        DeliveryPartner partner = createPartner();

        assertEquals(List.of(), partner.getCurrentOrders());
        assertThrows(UnsupportedOperationException.class,
                () -> partner.getCurrentOrders().add(createOrder()));
        assertEquals(List.of(), partner.getCurrentOrders());
    }

    @Test
    void deliveryPartnerRejectsNullAndDuplicateOrdersAndCanRemoveOrders() {
        DeliveryPartner partner = createPartner();
        Order order = createOrder();

        assertThrows(NullPointerException.class, () -> partner.addOrder(null));
        partner.addOrder(order);
        assertThrows(IllegalArgumentException.class,
                () -> partner.addOrder(order));
        assertThrows(NullPointerException.class,
                () -> partner.removeOrder(null));

        partner.removeOrder(order);
        assertEquals(List.of(), partner.getCurrentOrders());
    }

    private DeliveryPartner createPartner() {
        return createPartnerWithRating(4.8);
    }

    private DeliveryPartner createPartnerWithRating(double rating) {
        return new DeliveryPartner(
                "P1", "Partner", new Location(0.0, 0.0),
                PartnerCategory.BIKE, PartnerStatus.AVAILABLE, rating);
    }

    private Order createOrder() {
        Customer customer = new Customer(
                "C1", "Customer", new Location(1.0, 1.0));
        Restaurant restaurant = new Restaurant(
                "R1", "Restaurant", new Location(0.0, 0.0), true);
        return new Order("O1", customer, restaurant, List.of("Meal"), 0.0);
    }
}
