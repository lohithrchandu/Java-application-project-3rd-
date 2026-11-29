package services;

import allocation.PartnerAllocationStrategy;
import enums.OrderStatus;
import enums.PartnerStatus;
import exceptions.NoPartnerAvailableException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import models.DeliveryPartner;
import models.Order;
import utils.DistanceCalculator;

/**
 * Context service that filters partners and applies the configured allocation strategy.
 */
public class AllocationService {
    private final List<DeliveryPartner> partners;
    private PartnerAllocationStrategy strategy;

    /**
     * Creates an allocation service.
     *
     * @param partners the delivery partners managed by the service
     * @param strategy the allocation strategy
     * @throws NullPointerException if partners or strategy is {@code null}
     */
    public AllocationService(List<DeliveryPartner> partners,
                             PartnerAllocationStrategy strategy) {
        Objects.requireNonNull(partners, "partners cannot be null");
        Objects.requireNonNull(strategy, "strategy cannot be null");

        this.partners = new ArrayList<>(partners);
        for (DeliveryPartner partner : this.partners) {
            Objects.requireNonNull(partner, "partner cannot be null");
        }
        this.strategy = strategy;
    }

    /**
     * Changes the allocation strategy.
     *
     * @param strategy the new allocation strategy
     * @throws NullPointerException if strategy is {@code null}
     */
    public void setStrategy(PartnerAllocationStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy, "strategy cannot be null");
    }

    /**
     * Assigns an eligible partner to an order.
     *
     * @param order the order to assign
     * @return the chosen delivery partner
     * @throws NullPointerException if order is {@code null}
     * @throws IllegalStateException if the order already has an assigned partner
     * @throws IllegalStateException if the strategy returns a partner that is not eligible
     * @throws NoPartnerAvailableException if no eligible partner is found
     */
    public DeliveryPartner assign(Order order) {
        Objects.requireNonNull(order, "order cannot be null");
        if (order.getAssignedPartner() != null) {
            throw new IllegalStateException("Order already has an assigned partner");
        }

        List<DeliveryPartner> eligible = getEligiblePartners(order, new HashSet<>());
        Optional<DeliveryPartner> selected = strategy.allocate(order, eligible);
        DeliveryPartner partner = validateSelectedPartner(
                selected.orElseThrow(() -> noPartnerAvailable(order)), eligible);

        book(order, partner);
        return partner;
    }

    /**
     * Reassigns an order to a new eligible partner.
     *
     * @param order the order to reassign
     * @return the newly chosen delivery partner
     * @throws NullPointerException if order is {@code null}
     * @throws IllegalStateException if the order has no assigned partner
     * @throws IllegalStateException if the strategy returns a partner that is not eligible
     * @throws NoPartnerAvailableException if no replacement partner is found
     */
    public DeliveryPartner reassign(Order order) {
        Objects.requireNonNull(order, "order cannot be null");

        DeliveryPartner previous = order.getAssignedPartner();
        if (previous == null) {
            throw new IllegalStateException(
                    "Order has no assigned partner to reassign");
        }

        Set<DeliveryPartner> excluded = new HashSet<>();
        excluded.add(previous);

        List<DeliveryPartner> eligible = getEligiblePartners(order, excluded);
        Optional<DeliveryPartner> selected = strategy.allocate(order, eligible);
        DeliveryPartner partner = validateSelectedPartner(
                selected.orElseThrow(() -> noPartnerAvailable(order)), eligible);

        releasePartner(previous, order);
        book(order, partner);
        return partner;
    }

    /**
     * Adds a delivery partner to this service if it is not already managed.
     *
     * @param partner the delivery partner to add
     * @throws NullPointerException if partner is {@code null}
     */
    public void addPartner(DeliveryPartner partner) {
        Objects.requireNonNull(partner, "partner cannot be null");
        if (partners.contains(partner)) {
            return;
        }
        partners.add(partner);
    }

    /**
     * Releases the partner assigned to an order.
     *
     * @param order the order whose assigned partner will be released
     * @throws NullPointerException if order is {@code null}
     */
    public void release(Order order) {
        Objects.requireNonNull(order, "order cannot be null");

        DeliveryPartner partner = order.getAssignedPartner();
        if (partner == null) {
            return;
        }

        releasePartner(partner, order);
        order.setAssignedPartner(null);
    }

    /**
     * Finds partners that meet the allocation eligibility rules.
     *
     * @param order the order to allocate
     * @param excluded partners that must not be considered
     * @return eligible delivery partners
     * @throws NullPointerException if order or excluded is {@code null}
     */
    public List<DeliveryPartner> getEligiblePartners(Order order,
                                                      Set<DeliveryPartner> excluded) {
        Objects.requireNonNull(order, "order cannot be null");
        Objects.requireNonNull(excluded, "excluded cannot be null");

        List<DeliveryPartner> eligible = new ArrayList<>();
        for (DeliveryPartner partner : partners) {
            Objects.requireNonNull(partner, "partner cannot be null");

            boolean notOffline = partner.getStatus() != PartnerStatus.OFFLINE;
            boolean hasCapacity = partner.getCurrentOrders().size()
                    < partner.getCategory().getMaxCapacity();
            double distance = DistanceCalculator.distance(
                    partner.getLocation(),
                    order.getRestaurant().getLocation());
            boolean inRange = distance <= partner.getCategory().getMaxRangeKm();
            boolean notExcluded = !excluded.contains(partner);

            if (notOffline && hasCapacity && inRange && notExcluded) {
                eligible.add(partner);
            }
        }
        return eligible;
    }

    private void book(Order order, DeliveryPartner partner) {
        order.setAssignedPartner(partner);
        partner.addOrder(order);

        if (partner.getCurrentOrders().size()
                >= partner.getCategory().getMaxCapacity()) {
            partner.setStatus(PartnerStatus.BUSY);
        } else {
            partner.setStatus(PartnerStatus.AVAILABLE);
        }
        order.setStatus(OrderStatus.ASSIGNED);
    }

    private static DeliveryPartner validateSelectedPartner(
            DeliveryPartner selected, List<DeliveryPartner> eligible) {
        if (!eligible.contains(selected)) {
            throw new IllegalStateException(
                    "Strategy returned a non-eligible partner");
        }
        return selected;
    }

    private NoPartnerAvailableException noPartnerAvailable(Order order) {
        return new NoPartnerAvailableException(
                "No partner available for order " + order.getId());
    }

    private void releasePartner(DeliveryPartner partner, Order order) {
        partner.removeOrder(order);
        if (partner.getStatus() != PartnerStatus.OFFLINE
                && partner.getCurrentOrders().size()
                    < partner.getCategory().getMaxCapacity()) {
            partner.setStatus(PartnerStatus.AVAILABLE);
        }
    }
}
