package com.gather.backend.domain;

import allocation.BalancedScoreAllocation;
import allocation.CapacityBasedAllocation;
import allocation.NearestPartnerAllocation;
import allocation.PartnerAllocationStrategy;
import com.gather.backend.auth.UserAccount;
import com.gather.backend.auth.UserRole;
import com.gather.backend.catalog.DemoRestaurantCatalog;
import com.gather.backend.persistence.ApplicationSnapshot.OrderState;
import enums.OrderStatus;
import enums.PartnerStatus;
import fees.DeliveryFeeStrategy;
import fees.DistanceBasedFee;
import fees.FlatRateFee;
import fees.FreeAboveThresholdFee;
import fees.PeakHourFee;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import models.Customer;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import models.Restaurant;
import services.AllocationService;
import services.DelayMonitorService;
import services.DeliveryFeeCalculator;
import services.OrderService;
import services.PartnerService;
import services.ReassignmentService;
import utils.DistanceCalculator;
import utils.SystemTimeProvider;
import utils.TimeProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DomainRuntime {
    private final TimeProvider timeProvider = new SystemTimeProvider();
    private final AllocationService allocationService;
    private final DeliveryFeeCalculator feeCalculator;
    private final OrderService orderService;
    private final ReassignmentService reassignmentService;
    private final PartnerService partnerService;
    private final DelayMonitorService delayMonitorService;
    private final Map<String, DeliveryPartner> partnersByEmail =
            new HashMap<>();
    private final Map<String, String> partnerEmailsById =
            new HashMap<>();
    private String allocationStrategyName;
    private String feeStrategyName = "DISTANCE_BASED";

    public DomainRuntime(
            @Value("${app.allocation.strategy:BALANCED_SCORE}")
            String allocationStrategy) {
        this.allocationStrategyName = normalizeAllocationStrategy(
                allocationStrategy);
        this.allocationService = new AllocationService(
                new ArrayList<>(), allocationStrategy(this.allocationStrategyName));
        this.feeCalculator = new DeliveryFeeCalculator(
                feeStrategy(feeStrategyName), timeProvider);
        this.orderService = new OrderService(
                allocationService, feeCalculator, timeProvider);
        this.reassignmentService = new ReassignmentService(orderService);
        this.partnerService = new PartnerService(
                allocationService, reassignmentService, orderService);
        this.delayMonitorService = new DelayMonitorService(
                orderService, timeProvider);
    }

    public synchronized void registerPartner(
            UserAccount account,
            PartnerStatus initialStatus) {
        if (account.role() != UserRole.DELIVERY_PARTNER
                || partnersByEmail.containsKey(account.email())) {
            return;
        }
        String partnerId = partnerId(account.email());
        DeliveryPartner partner = new DeliveryPartner(
                partnerId,
                account.name(),
                new Location(account.x(), account.y()),
                account.category(),
                initialStatus,
                5.0);
        partnersByEmail.put(account.email(), partner);
        partnerEmailsById.put(partnerId, account.email());
        partnerService.registerPartner(partner);
    }

    public synchronized void restoreOrders(
            List<OrderState> states) {
        if (!orderService.getAllOrders().isEmpty()) {
            return;
        }
        for (OrderState state : states) {
            Restaurant restaurant = new Restaurant(
                    state.restaurantId(), state.restaurantName(),
                    new Location(state.restaurantX(), state.restaurantY()),
                    state.restaurantOpen());
            Customer customer = new Customer(
                    state.customerEmail(),
                    state.customerName(),
                    new Location(state.customerX(), state.customerY()));
            Order order = new Order(
                    state.id(), customer, restaurant,
                    state.items(), state.totalAmount());
            order.setFee(state.fee());
            order.setStatus(state.status());
            order.setPlacedAt(state.placedAt());
            order.setExpectedBy(state.expectedBy());
            order.setDeliveredAt(state.deliveredAt());

            DeliveryPartner assigned = partnerForEmail(
                    state.assignedPartnerEmail());
            if (assigned != null) {
                order.setAssignedPartner(assigned);
                assigned.addOrder(order);
            }
            DeliveryPartner deliveredBy = partnerForEmail(
                    state.deliveredByEmail());
            order.setDeliveredBy(deliveredBy);
            orderService.restoreOrder(order);
        }
        orderService.assignPendingOrders();
        reassignmentService.retryPendingReassignments();
    }

    public synchronized void setPartnerStatus(
            String email,
            PartnerStatus status) {
        DeliveryPartner partner = partnerForEmail(email);
        if (status == PartnerStatus.OFFLINE) {
            if (partner.getStatus() != PartnerStatus.OFFLINE) {
                partnerService.goOffline(partner.getId());
            }
        } else if (partner.getStatus() == PartnerStatus.OFFLINE) {
            partnerService.goOnline(partner.getId());
            if (status == PartnerStatus.BUSY
                    && partner.getCurrentOrders().size()
                    < partner.getCategory().getMaxCapacity()) {
                partner.setStatus(PartnerStatus.BUSY);
            }
        } else if (status == PartnerStatus.BUSY) {
            partner.setStatus(PartnerStatus.BUSY);
        } else {
            partner.setStatus(partner.getCurrentOrders().size()
                    >= partner.getCategory().getMaxCapacity()
                    ? PartnerStatus.BUSY : PartnerStatus.AVAILABLE);
        }
    }

    public synchronized DeliveryPartner partnerForEmail(String email) {
        if (email == null) {
            return null;
        }
        DeliveryPartner partner = partnersByEmail.get(email);
        if (partner == null) {
            throw new IllegalArgumentException(
                    "Delivery partner is not registered: " + email);
        }
        return partner;
    }

    public synchronized String emailForPartnerId(String partnerId) {
        return partnerEmailsById.get(partnerId);
    }

    public synchronized List<DeliveryPartner> partners() {
        return partnerService.getPartners();
    }

    public AllocationService allocationService() {
        return allocationService;
    }

    public OrderService orderService() {
        return orderService;
    }

    public DelayMonitorService delayMonitorService() {
        return delayMonitorService;
    }

    public synchronized void setAllocationStrategy(String name) {
        String normalized = normalizeAllocationStrategy(name);
        allocationService.setStrategy(allocationStrategy(normalized));
        allocationStrategyName = normalized;
    }

    public synchronized void setFeeStrategy(String name) {
        String normalized = normalizeFeeStrategy(name);
        feeCalculator.setStrategy(feeStrategy(normalized));
        feeStrategyName = normalized;
    }

    public synchronized String allocationStrategyName() {
        return allocationStrategyName;
    }

    public synchronized String feeStrategyName() {
        return feeStrategyName;
    }

    public synchronized void restoreStrategies(
            String allocationName,
            String feeName) {
        setAllocationStrategy(allocationName);
        setFeeStrategy(feeName);
    }

    public double calculateDeliveryFee(
            Customer customer,
            Restaurant restaurant,
            List<String> items,
            double subtotal) {
        Order preview = new Order(
                "FEE-PREVIEW", customer, restaurant, items, subtotal);
        double distanceKm = DistanceCalculator.distance(
                restaurant.getLocation(), customer.getLocation());
        return feeCalculator.calculate(preview, distanceKm);
    }

    public synchronized List<Order> orders() {
        return orderService.getAllOrders();
    }

    public synchronized String ownerEmailForOrder(String orderId) {
        return orderService.getOrder(orderId).getCustomer().getId();
    }

    public synchronized void handlePartnerTransition(
            String partnerEmail, String orderId, OrderStatus nextStatus) {
        Order order = orderService.getOrder(orderId);
        if (!partnerEmail.equals(emailForPartnerId(
                order.getAssignedPartner() == null
                        ? null : order.getAssignedPartner().getId()))) {
            throw new IllegalArgumentException(
                    "The order is not assigned to this partner");
        }
        if (nextStatus == OrderStatus.PICKED_UP) {
            orderService.markPickedUp(orderId);
        } else if (nextStatus == OrderStatus.DELIVERED) {
            orderService.markDelivered(orderId);
        } else {
            throw new IllegalArgumentException(
                    "Partner transition must be PICKED_UP or DELIVERED");
        }
    }

    public synchronized Map<String, PartnerStatus> partnerStatuses() {
        Map<String, PartnerStatus> result = new HashMap<>();
        partnersByEmail.forEach((email, partner) ->
                result.put(email, partner.getStatus()));
        return Map.copyOf(result);
    }

    private static String partnerId(String email) {
        return "P-" + UUID.nameUUIDFromBytes(
                email.getBytes(StandardCharsets.UTF_8));
    }

    private static String normalizeAllocationStrategy(String value) {
        String normalized = value.trim().toUpperCase();
        allocationStrategy(normalized);
        return normalized;
    }

    private static String normalizeFeeStrategy(String value) {
        String normalized = value.trim().toUpperCase();
        feeStrategy(normalized);
        return normalized;
    }

    private static PartnerAllocationStrategy allocationStrategy(String name) {
        return switch (name) {
            case "NEAREST" -> new NearestPartnerAllocation();
            case "CAPACITY" -> new CapacityBasedAllocation();
            case "BALANCED_SCORE" -> new BalancedScoreAllocation();
            default -> throw new IllegalArgumentException(
                    "Unknown allocation strategy: " + name);
        };
    }

    private static DeliveryFeeStrategy feeStrategy(String name) {
        return switch (name) {
            case "DISTANCE_BASED" -> new DistanceBasedFee();
            case "FLAT_RATE" -> new FlatRateFee();
            case "FREE_ABOVE_THRESHOLD" -> new FreeAboveThresholdFee();
            case "PEAK_HOUR" -> new PeakHourFee();
            default -> throw new IllegalArgumentException(
                    "Unknown delivery fee strategy: " + name);
        };
    }
}
