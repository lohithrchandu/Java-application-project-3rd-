import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import enums.OrderStatus;
import java.util.ArrayList;
import java.util.List;
import models.Customer;
import models.Location;
import models.Order;
import models.Restaurant;
import org.junit.jupiter.api.Test;

class OrderTest {

    @Test
    void constructorCopiesItemsAndUsesPlacedStatus() {
        List<String> items = new ArrayList<>(List.of("meal"));
        Order order = createOrder(items);

        items.add("drink");

        assertEquals(List.of("meal"), order.getItems());
        assertEquals(OrderStatus.PLACED, order.getStatus());
        assertThrows(UnsupportedOperationException.class,
                () -> order.getItems().add("dessert"));
    }

    @Test
    void constructorTreatsNullItemsAsEmpty() {
        Order order = createOrder(null);

        assertEquals(List.of(), order.getItems());
    }

    @Test
    void constructorRejectsMissingRequiredValuesAndNegativeTotal() {
        Customer customer = customer();
        Restaurant restaurant = restaurant();

        assertThrows(NullPointerException.class,
                () -> new Order(null, customer, restaurant, List.of(), 10.0));
        assertThrows(NullPointerException.class,
                () -> new Order("O1", null, restaurant, List.of(), 10.0));
        assertThrows(NullPointerException.class,
                () -> new Order("O1", customer, null, List.of(), 10.0));
        assertThrows(IllegalArgumentException.class,
                () -> new Order("O1", customer, restaurant, List.of(), -1.0));
    }

    @Test
    void constructorAcceptsZeroAndRejectsNonFiniteTotals() {
        Customer customer = customer();
        Restaurant restaurant = restaurant();
        Order zeroTotalOrder = new Order(
                "O1", customer, restaurant, List.of(), 0.0);

        assertEquals(0.0, zeroTotalOrder.getTotalAmount());
        assertThrows(IllegalArgumentException.class,
                () -> new Order("O1", customer, restaurant, List.of(), Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new Order("O1", customer, restaurant, List.of(),
                        Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
                () -> new Order("O1", customer, restaurant, List.of(),
                        Double.NEGATIVE_INFINITY));
    }

    @Test
    void setStatusAcceptsValueAndRejectsNull() {
        Order order = createOrder(List.of());
        order.setStatus(OrderStatus.ASSIGNED);

        assertEquals(OrderStatus.ASSIGNED, order.getStatus());
        assertThrows(NullPointerException.class, () -> order.setStatus(null));
    }

    @Test
    void setFeeAcceptsZeroAndRejectsInvalidValues() {
        Order order = createOrder(List.of());
        order.setFee(0.0);
        assertEquals(0.0, order.getFee());

        assertThrows(IllegalArgumentException.class, () -> order.setFee(-1.0));
        assertThrows(IllegalArgumentException.class,
                () -> order.setFee(Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> order.setFee(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
                () -> order.setFee(Double.NEGATIVE_INFINITY));
    }

    private Order createOrder(List<String> items) {
        return new Order("O1", customer(), restaurant(), items, 100.0);
    }

    private Customer customer() {
        return new Customer("C1", "Customer", new Location(0, 0));
    }

    private Restaurant restaurant() {
        return new Restaurant("R1", "Restaurant", new Location(1, 1), true);
    }
}
