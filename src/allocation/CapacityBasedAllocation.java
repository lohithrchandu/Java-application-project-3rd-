package allocation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import models.DeliveryPartner;
import models.Order;
import utils.DistanceCalculator;

/**
 * Allocation strategy that selects the partner with the most free capacity.
 */
public class CapacityBasedAllocation implements PartnerAllocationStrategy {

    /**
     * Creates a capacity-based allocation strategy.
     */
    public CapacityBasedAllocation() {
    }

    /**
     * Chooses the candidate with the greatest remaining capacity.
     * Remaining-capacity ties are resolved by closest to the restaurant,
     * then by lower partner id.
     * This method does not modify the order or any candidate.
     *
     * @param order the order to allocate
     * @param candidates the eligible delivery partners
     * @return the partner with the most free capacity, or an empty Optional if candidates are empty
     * @throws NullPointerException if order or candidates is {@code null}
     */
    @Override
    public Optional<DeliveryPartner> allocate(Order order, List<DeliveryPartner> candidates) {
        Objects.requireNonNull(order, "order cannot be null");
        Objects.requireNonNull(candidates, "candidates cannot be null");

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        DeliveryPartner best = null;
        int bestFreeCapacity = Integer.MIN_VALUE;
        double bestDistance = Double.POSITIVE_INFINITY;
        models.Location restaurantLocation = order.getRestaurant().getLocation();

        for (DeliveryPartner candidate : candidates) {
            Objects.requireNonNull(candidate, "candidate cannot be null");

            int freeCapacity = candidate.getCategory().getMaxCapacity()
                    - candidate.getCurrentOrders().size();
            double distance = DistanceCalculator.distance(
                    candidate.getLocation(),
                    restaurantLocation);

            if (best == null
                    || freeCapacity > bestFreeCapacity
                    || (freeCapacity == bestFreeCapacity
                        && Double.compare(distance, bestDistance) < 0)
                    || (freeCapacity == bestFreeCapacity
                        && Double.compare(distance, bestDistance) == 0
                        && candidate.getId().compareTo(best.getId()) < 0)) {
                best = candidate;
                bestFreeCapacity = freeCapacity;
                bestDistance = distance;
            }
        }

        return Optional.of(best);
    }
}
