package allocation;

import java.util.List;
import java.util.Optional;
import models.DeliveryPartner;
import models.Order;

/**
 * Strategy for selecting a delivery partner for an order.
 */
public interface PartnerAllocationStrategy {
    /**
     * Chooses the best partner for the order from the given candidates.
     * Candidates are already filtered for availability, capacity, and range.
     * This method must not modify the order or any partner.
     *
     * @param order the order to allocate
     * @param candidates the eligible delivery partners
     * @return the chosen partner, or an empty Optional if no partner is selected
     */
    Optional<DeliveryPartner> allocate(Order order, List<DeliveryPartner> candidates);
}
