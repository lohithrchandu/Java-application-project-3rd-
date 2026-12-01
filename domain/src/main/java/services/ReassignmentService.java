package services;

import enums.OrderStatus;
import enums.PartnerStatus;
import java.util.List;
import java.util.Objects;
import models.DeliveryPartner;
import models.Order;

/**
 * Handles partner outages and retries orders that are awaiting reassignment.
 */
public class ReassignmentService {
    private final OrderService orderService;

    /**
     * Creates a reassignment service.
     *
     * @param orderService the service that owns order state transitions
     * @throws NullPointerException if orderService is {@code null}
     */
    public ReassignmentService(OrderService orderService) {
        this.orderService = Objects.requireNonNull(
                orderService, "orderService cannot be null");
    }

    /**
     * Takes a partner offline and reassigns its assigned orders where possible.
     * Picked-up and delayed orders stay with that partner; orders already
     * {@code REASSIGNING} are left for a later retry.
     *
     * @param partner the partner going offline
     * @return the number of orders successfully reassigned
     * @throws NullPointerException if partner is {@code null}
     * @throws IllegalStateException if partner is already offline
     */
    public int handlePartnerOffline(DeliveryPartner partner) {
        Objects.requireNonNull(partner, "partner cannot be null");
        if (partner.getStatus() == PartnerStatus.OFFLINE) {
            throw new IllegalStateException(
                    "Partner " + partner.getId() + " is already offline");
        }

        partner.setStatus(PartnerStatus.OFFLINE);
        List<Order> partnerOrders = orderService.getOrdersForPartner(partner);
        int reassignedCount = 0;
        for (Order order : partnerOrders) {
            if (order.getStatus() == OrderStatus.ASSIGNED
                    && orderService.reassignOrder(order.getId())) {
                reassignedCount++;
            }
        }
        return reassignedCount;
    }

    /**
     * Retries orders currently waiting for a replacement partner.
     *
     * @return the number of orders successfully reassigned
     */
    public int retryPendingReassignments() {
        List<Order> pendingOrders =
                orderService.getOrdersByStatus(OrderStatus.REASSIGNING);
        int reassignedCount = 0;
        for (Order order : pendingOrders) {
            if (orderService.reassignOrder(order.getId())) {
                reassignedCount++;
            }
        }
        return reassignedCount;
    }
}
