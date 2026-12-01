package com.gather.backend.auth;

import java.util.Set;
import models.PartnerCategory;

public record UserAccount(
        String email,
        String name,
        String passwordHash,
        UserRole role,
        Double x,
        Double y,
        PartnerCategory category,
        Set<String> ownedRestaurantIds) {
    public UserAccount {
        ownedRestaurantIds = Set.copyOf(ownedRestaurantIds);
    }

    public boolean ownsRestaurant(String restaurantId) {
        return ownedRestaurantIds.contains(restaurantId);
    }
}
