package com.gather.backend.persistence;

import com.gather.backend.auth.UserAccount;
import com.gather.backend.catalog.DemoRestaurantCatalog.RestaurantState;
import enums.OrderStatus;
import enums.PartnerStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record ApplicationSnapshot(
        Map<String, UserAccount> users,
        List<RestaurantState> restaurants,
        Map<String, AddressState> addresses,
        Map<String, List<CartLineState>> carts,
        Map<String, CheckoutState> checkouts,
        Map<String, String> pendingCheckoutByCustomer,
        List<OrderState> orders,
        Map<String, PartnerStatus> partnerStatuses,
        Map<String, List<LocationPointState>> trackingPaths,
        Map<String, AddressState> orderAddresses,
        String allocationStrategy,
        String feeStrategy,
        int schemaVersion) {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    public record AddressState(
            String label,
            String addressLine,
            String city,
            String postalCode,
            double latitude,
            double longitude) {
    }

    public record CartLineState(String menuItemId, int quantity) {
    }

    public record CheckoutState(
            String providerOrderId,
            String customerEmail,
            String status,
            String failureDescription,
            String currency,
            String feeStrategy,
            long amount,
            String orderNumber,
            LocalDateTime createdAt,
            AddressState address,
            Map<String, Integer> cartSnapshot,
            Map<String, List<String>> itemsByRestaurant,
            Map<String, Double> subtotalByRestaurant,
            List<String> orderIds) {
    }

    public record OrderState(
            String id,
            String customerEmail,
            String customerName,
            double customerX,
            double customerY,
            double destinationLatitude,
            double destinationLongitude,
            String restaurantId,
            String restaurantName,
            double restaurantX,
            double restaurantY,
            boolean restaurantOpen,
            List<String> items,
            double totalAmount,
            double fee,
            OrderStatus status,
            String assignedPartnerEmail,
            String deliveredByEmail,
            LocalDateTime placedAt,
            LocalDateTime expectedBy,
            LocalDateTime deliveredAt) {
    }

    public record LocationPointState(
            double latitude,
            double longitude,
            String recordedAt) {
    }
}
