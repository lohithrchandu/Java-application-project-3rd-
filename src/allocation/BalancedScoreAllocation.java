package allocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import utils.DistanceCalculator;

/**
 * Selects a partner using a weighted balance of distance, load, and rating.
 *
 * <p>Lower scores are better. The score is {@code 0.5 * normalisedDistance
 * + 0.3 * normalisedLoad + 0.2 * (1 - normalisedRating)}. Distance is
 * partner-to-restaurant distance divided by the largest candidate distance;
 * load is current orders divided by category capacity; and rating is the
 * non-negative rating divided by the highest candidate rating. Each
 * normalised term is clamped to {@code [0, 1]}. A zero maximum distance
 * normalises to zero, a non-positive maximum rating normalises to zero, and
 * a category capacity of zero is treated as full load. Score ties are
 * resolved by lower partner id.</p>
 */
public class BalancedScoreAllocation implements PartnerAllocationStrategy {
    private static final double DISTANCE_WEIGHT = 0.5;
    private static final double LOAD_WEIGHT = 0.3;
    private static final double RATING_WEIGHT = 0.2;

    /**
     * Creates a balanced-score allocation strategy.
     */
    public BalancedScoreAllocation() {
    }

    /**
     * Chooses the candidate with the lowest normalised weighted score.
     * This method does not modify the order or any candidate.
     *
     * @param order the order to allocate
     * @param candidates the eligible delivery partners
     * @return the lowest-scoring partner, or an empty Optional if candidates are empty
     * @throws NullPointerException if order, candidates, or a candidate is {@code null}
     */
    @Override
    public Optional<DeliveryPartner> allocate(
            Order order, List<DeliveryPartner> candidates) {
        Objects.requireNonNull(order, "order cannot be null");
        Objects.requireNonNull(candidates, "candidates cannot be null");

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        Location restaurantLocation = order.getRestaurant().getLocation();
        List<Double> distances = new ArrayList<>(candidates.size());
        double maximumDistance = 0.0;
        double maximumRating = Double.NEGATIVE_INFINITY;

        for (DeliveryPartner candidate : candidates) {
            Objects.requireNonNull(candidate, "candidate cannot be null");

            double distance = DistanceCalculator.distance(
                    candidate.getLocation(), restaurantLocation);
            distances.add(distance);
            maximumDistance = Math.max(maximumDistance, distance);
            maximumRating = Math.max(maximumRating, candidate.getRating());
        }

        DeliveryPartner best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int i = 0; i < candidates.size(); i++) {
            DeliveryPartner candidate = candidates.get(i);
            double normalisedDistance = normaliseDistance(
                    distances.get(i), maximumDistance);
            double normalisedLoad = normaliseLoad(candidate);
            double normalisedRating = normaliseRating(
                    candidate.getRating(), maximumRating);
            double score = DISTANCE_WEIGHT * normalisedDistance
                    + LOAD_WEIGHT * normalisedLoad
                    + RATING_WEIGHT * (1.0 - normalisedRating);

            int scoreComparison = Double.compare(score, bestScore);
            if (best == null
                    || scoreComparison < 0
                    || (scoreComparison == 0
                        && candidate.getId().compareTo(best.getId()) < 0)) {
                best = candidate;
                bestScore = score;
            }
        }

        return Optional.of(best);
    }

    private static double normaliseDistance(
            double distance, double maximumDistance) {
        if (maximumDistance == 0.0) {
            return 0.0;
        }
        if (Double.isInfinite(maximumDistance)) {
            return Double.isFinite(distance) ? 0.0 : 1.0;
        }
        return clampUnit(distance / maximumDistance);
    }

    private static double normaliseLoad(DeliveryPartner partner) {
        int maximumCapacity = partner.getCategory().getMaxCapacity();
        if (maximumCapacity <= 0) {
            return 1.0;
        }
        return clampUnit(
                (double) partner.getCurrentOrders().size() / maximumCapacity);
    }

    private static double normaliseRating(double rating, double maximumRating) {
        if (maximumRating <= 0.0) {
            return 0.0;
        }
        return clampUnit(Math.max(0.0, rating) / maximumRating);
    }

    private static double clampUnit(double value) {
        if (Double.isNaN(value) || value <= 0.0) {
            return 0.0;
        }
        if (value >= 1.0) {
            return 1.0;
        }
        return value;
    }
}
