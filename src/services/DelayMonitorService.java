package services;

import enums.OrderStatus;
import enums.PartnerStatus;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import models.Order;
import utils.TimeProvider;

/**
 * Finds and handles orders whose expected delivery time has passed.
 */
public class DelayMonitorService {
    private final OrderService orderService;
    private final TimeProvider timeProvider;

    /**
     * Creates a delay monitor.
     *
     * @param orderService the service that owns order state transitions
     * @param timeProvider the source of the current time
     * @throws NullPointerException if either dependency is {@code null}
     */
    public DelayMonitorService(OrderService orderService,
                               TimeProvider timeProvider) {
        this.orderService = Objects.requireNonNull(
                orderService, "orderService cannot be null");
        this.timeProvider = Objects.requireNonNull(
                timeProvider, "timeProvider cannot be null");
    }

    /**
     * Finds assigned or picked-up orders whose expected time is strictly
     * earlier than the current time.
     *
     * @return an unmodifiable snapshot of late orders
     */
    public List<Order> findDelayedOrders() {
        LocalDateTime now = timeProvider.now();
        List<Order> delayedOrders = new ArrayList<>();
        collectLateOrders(
                orderService.getOrdersByStatus(OrderStatus.ASSIGNED),
                now, delayedOrders);
        collectLateOrders(
                orderService.getOrdersByStatus(OrderStatus.PICKED_UP),
                now, delayedOrders);
        return Collections.unmodifiableList(delayedOrders);
    }

    /**
     * Reassigns late assigned orders and marks late picked-up orders delayed.
     * Successfully reassigned orders have their expected time reset. When a
     * reassignment fails, an order held by an online partner resumes its
     * {@code ASSIGNED} status and remains late for the next run; an order
     * held by an offline partner remains {@code REASSIGNING}.
     *
     * @return counts of successful reassignments, newly delayed orders, and
     *         failed reassignments
     */
    public DelayReport handleDelays() {
        int reassignedCount = 0;
        int markedDelayedCount = 0;
        int failedReassignmentCount = 0;
        for (Order order : findDelayedOrders()) {
            if (order.getStatus() == OrderStatus.ASSIGNED) {
                if (orderService.reassignOrder(order.getId())) {
                    orderService.resetExpectedBy(order.getId());
                    reassignedCount++;
                } else {
                    if (order.getAssignedPartner().getStatus()
                            != PartnerStatus.OFFLINE) {
                        orderService.resumeAssignment(order.getId());
                    }
                    failedReassignmentCount++;
                }
            } else if (order.getStatus() == OrderStatus.PICKED_UP) {
                orderService.markDelayed(order.getId());
                markedDelayedCount++;
            }
        }
        return new DelayReport(
                reassignedCount, markedDelayedCount, failedReassignmentCount);
    }

    private void collectLateOrders(List<Order> candidates,
                                   LocalDateTime now,
                                   List<Order> delayedOrders) {
        for (Order order : candidates) {
            LocalDateTime expectedBy = order.getExpectedBy();
            if (expectedBy != null && expectedBy.isBefore(now)) {
                delayedOrders.add(order);
            }
        }
    }
}
