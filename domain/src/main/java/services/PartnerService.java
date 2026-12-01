package services;

import enums.OrderStatus;
import enums.PartnerStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import models.DeliveryPartner;
import models.Order;

/**
 * Registers delivery partners and coordinates their availability.
 */
public class PartnerService {
    private final AllocationService allocationService;
    private final ReassignmentService reassignmentService;
    private final OrderService orderService;
    private final Map<String, DeliveryPartner> partners = new LinkedHashMap<>();

    /**
     * Creates a partner service.
     *
     * @param allocationService the service that allocates partners
     * @param reassignmentService the service that handles partner outages
     * @param orderService the service that owns orders
     * @throws NullPointerException if any dependency is {@code null}
     */
    public PartnerService(AllocationService allocationService,
                          ReassignmentService reassignmentService,
                          OrderService orderService) {
        this.allocationService = Objects.requireNonNull(
                allocationService, "allocationService cannot be null");
        this.reassignmentService = Objects.requireNonNull(
                reassignmentService, "reassignmentService cannot be null");
        this.orderService = Objects.requireNonNull(
                orderService, "orderService cannot be null");
    }

    /**
     * Registers a partner and uses its capacity to assign waiting orders.
     *
     * @param partner the partner to register
     * @throws NullPointerException if partner is {@code null}
     * @throws IllegalArgumentException if a partner with the same id is
     *         already registered
     */
    public void registerPartner(DeliveryPartner partner) {
        Objects.requireNonNull(partner, "partner cannot be null");
        if (partners.containsKey(partner.getId())) {
            throw new IllegalArgumentException(
                    "Partner id is already registered: " + partner.getId());
        }

        allocationService.addPartner(partner);
        partners.put(partner.getId(), partner);
        orderService.assignPendingOrders();
        reassignmentService.retryPendingReassignments();
    }

    /**
     * Gets a registered partner.
     *
     * @param id the partner id
     * @return the registered partner
     * @throws IllegalArgumentException if the id is unknown
     */
    public DeliveryPartner getPartner(String id) {
        Objects.requireNonNull(id, "id cannot be null");
        DeliveryPartner partner = partners.get(id);
        if (partner == null) {
            throw new IllegalArgumentException("Unknown partner id: " + id);
        }
        return partner;
    }

    /**
     * Gets an unmodifiable snapshot of registered partners.
     *
     * @return an unmodifiable snapshot
     */
    public List<DeliveryPartner> getPartners() {
        return Collections.unmodifiableList(
                new ArrayList<>(partners.values()));
    }

    /**
     * Takes a registered partner offline and reassigns eligible orders.
     *
     * @param id the partner id
     * @return the number of orders successfully reassigned
     * @throws IllegalArgumentException if the id is unknown
     * @throws IllegalStateException if the partner is already offline
     */
    public int goOffline(String id) {
        return reassignmentService.handlePartnerOffline(getPartner(id));
    }

    /**
     * Brings an offline partner online and resumes its held orders before
     * assigning pending orders or retrying other reassignments.
     *
     * @param id the partner id
     * @throws IllegalArgumentException if the id is unknown
     * @throws IllegalStateException if the partner is not offline
     */
    public void goOnline(String id) {
        DeliveryPartner partner = getPartner(id);
        if (partner.getStatus() != PartnerStatus.OFFLINE) {
            throw new IllegalStateException(
                    "Partner " + partner.getId() + " is not offline");
        }

        if (partner.getCurrentOrders().size()
                >= partner.getCategory().getMaxCapacity()) {
            partner.setStatus(PartnerStatus.BUSY);
        } else {
            partner.setStatus(PartnerStatus.AVAILABLE);
        }

        List<Order> partnerOrders = orderService.getOrdersForPartner(partner);
        for (Order order : partnerOrders) {
            if (order.getStatus() == OrderStatus.REASSIGNING) {
                orderService.resumeAssignment(order.getId());
            }
        }
        orderService.assignPendingOrders();
        reassignmentService.retryPendingReassignments();
    }
}
