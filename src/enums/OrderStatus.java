package enums;

/**
 * Lifecycle states of a customer order.
 */
public enum OrderStatus {
    PLACED,
    ASSIGNED,
    PICKED_UP,
    DELIVERED,
    CANCELLED,
    DELAYED,
    REASSIGNING
}
