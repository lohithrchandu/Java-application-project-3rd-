package allocation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import utils.DistanceCalculator;

/**
 * Allocation strategy that selects the partner closest to the restaurant.
 */
public class NearestPartnerAllocation implements PartnerAllocationStrategy {

    /**
     * Creates a nearest-partner allocation strategy.
     */
    public NearestPartnerAllocation() {
    }

    /**
     * Chooses the candidate closest to the order's restaurant.
     * Distance ties are resolved by higher rating, then lower partner id.
     * This method does not modify the order or any candidate.
     *
     * @param order the order to allocate
     * @param candidates the eligible delivery partners
     * @return the closest matching partner, or an empty Optional if candidates are empty
     * @throws NullPointerException if order or candidates is {@code null}
     */
    @Override
    public Optional<DeliveryPartner> allocate(Order order, List<DeliveryPartner> candidates) {
        Objects.requireNonNull(order, "order cannot be null");
        Objects.requireNonNull(candidates, "candidates cannot be null");

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        Location restaurantLocation = order.getRestaurant().getLocation();
        DeliveryPartner best = null;
        double bestDistance = Double.POSITIVE_INFINITY;

        for (DeliveryPartner candidate : candidates) {
            Objects.requireNonNull(candidate, "candidate cannot be null");

            double distance = DistanceCalculator.distance(
                    candidate.getLocation(),
                    restaurantLocation);

            if (best == null
                    || Double.compare(distance, bestDistance) < 0
                    || (Double.compare(distance, bestDistance) == 0
                        && compareTieBreak(candidate, best) < 0)) {
                best = candidate;
                bestDistance = distance;
            }
        }

        return Optional.of(best);
    }

    private int compareTieBreak(DeliveryPartner first, DeliveryPartner second) {
        int ratingComparison = Double.compare(second.getRating(), first.getRating());
        if (ratingComparison != 0) {
            return ratingComparison;
        }

        return first.getId().compareTo(second.getId());
    }
}
