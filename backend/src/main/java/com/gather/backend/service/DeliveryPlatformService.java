package com.gather.backend.service;

import com.gather.backend.api.dto.AdminOverviewResponse;
import com.gather.backend.api.dto.AdminPaymentResponse;
import com.gather.backend.api.dto.CartResponse;
import com.gather.backend.api.dto.CheckoutResponse;
import com.gather.backend.api.dto.CustomerSummaryResponse;
import com.gather.backend.api.dto.DeliveryAddressRequest;
import com.gather.backend.api.dto.DeliveryAddressResponse;
import com.gather.backend.api.dto.LocationPointResponse;
import com.gather.backend.api.dto.MenuItemResponse;
import com.gather.backend.api.dto.MenuItemRequest;
import com.gather.backend.api.dto.OrderResponse;
import com.gather.backend.api.dto.PartnerResponse;
import com.gather.backend.api.dto.PaymentResponse;
import com.gather.backend.api.dto.RestaurantRequest;
import com.gather.backend.api.dto.RestaurantResponse;
import com.gather.backend.api.dto.TrackingResponse;
import com.gather.backend.api.error.ResourceConflictException;
import com.gather.backend.api.error.ResourceNotFoundException;
import com.gather.backend.auth.InMemoryUserStore;
import com.gather.backend.auth.UserAccount;
import com.gather.backend.auth.UserRole;
import com.gather.backend.catalog.DemoRestaurantCatalog;
import com.gather.backend.catalog.DemoRestaurantCatalog.SeededMenuItem;
import com.gather.backend.catalog.DemoRestaurantCatalog.SeededRestaurant;
import com.gather.backend.config.LocationProjection;
import com.gather.backend.domain.DomainRuntime;
import com.gather.backend.persistence.ApplicationSnapshot;
import com.gather.backend.persistence.ApplicationSnapshot.AddressState;
import com.gather.backend.persistence.ApplicationSnapshot.CartLineState;
import com.gather.backend.persistence.ApplicationSnapshot.CheckoutState;
import com.gather.backend.persistence.ApplicationSnapshot.LocationPointState;
import com.gather.backend.persistence.ApplicationSnapshot.OrderState;
import com.gather.backend.persistence.ApplicationStatePersistence;
import enums.OrderStatus;
import enums.PartnerStatus;
import exceptions.InvalidOrderStateException;
import exceptions.OrderNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import models.Customer;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import models.Restaurant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import utils.DistanceCalculator;

@Service
@org.springframework.core.annotation.Order(2)
public class DeliveryPlatformService implements ApplicationRunner {
    private static final String PAYMENT_MODE = "LOCAL_SIMULATION";
    private static final String CURRENCY = "INR";
    private static final int MAX_TRACKING_POINTS = 1000;

    private final DemoRestaurantCatalog catalog;
    private final InMemoryUserStore userStore;
    private final DomainRuntime domain;
    private final LocationProjection locationProjection;
    private final ApplicationStatePersistence persistence;
    private final ObjectProvider<SimpMessagingTemplate> messagingTemplate;
    private final String originCity;
    private final Map<String, AddressState> addresses = new HashMap<>();
    private final Map<String, LinkedHashMap<String, Integer>> carts =
            new HashMap<>();
    private final Map<String, CheckoutState> checkouts =
            new LinkedHashMap<>();
    private final Map<String, String> pendingCheckoutByCustomer =
            new HashMap<>();
    private final Map<String, List<LocationPointState>> trackingPaths =
            new HashMap<>();
    private final Map<String, AddressState> orderAddresses =
            new HashMap<>();

    public DeliveryPlatformService(
            DemoRestaurantCatalog catalog,
            InMemoryUserStore userStore,
            DomainRuntime domain,
            LocationProjection locationProjection,
            ApplicationStatePersistence persistence,
            ObjectProvider<SimpMessagingTemplate> messagingTemplate,
            @Value("${app.location.city}") String originCity) {
        this.catalog = catalog;
        this.userStore = userStore;
        this.domain = domain;
        this.locationProjection = locationProjection;
        this.persistence = persistence;
        this.messagingTemplate = messagingTemplate;
        this.originCity = originCity;
    }

    @Override
    @Transactional
    public synchronized void run(ApplicationArguments args) {
        var storedSnapshot = persistence.load();
        if (storedSnapshot.isPresent()) {
            ApplicationSnapshot snapshot = storedSnapshot.get();
            if (snapshot.schemaVersion()
                    > ApplicationSnapshot.CURRENT_SCHEMA_VERSION) {
                throw new IllegalStateException(
                        "Persisted application state uses a newer schema");
            }
            restore(snapshot);
            if (snapshot.schemaVersion()
                    < ApplicationSnapshot.CURRENT_SCHEMA_VERSION) {
                catalog.enableDefaultMenuItems();
            }
        }
        for (UserAccount account : userStore.snapshot().values()) {
            if (account.role() == UserRole.DELIVERY_PARTNER) {
                domain.registerPartner(
                        account,
                        storedPartnerStatus(account.email()));
            }
        }
        storedSnapshot.ifPresent(snapshot ->
                domain.restoreOrders(snapshot.orders()));
        saveSnapshot();
    }

    public synchronized void registerPartnerAccount(String email) {
        UserAccount account = userStore.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"));
        domain.registerPartner(account, PartnerStatus.AVAILABLE);
        saveSnapshot();
    }

    public synchronized void persistAccountChanges() {
        saveSnapshot();
    }

    public synchronized List<RestaurantResponse> restaurants() {
        return catalog.findAll().stream()
                .map(this::restaurantResponse)
                .toList();
    }

    public synchronized List<RestaurantResponse> restaurantsForOwner(
            String email) {
        return catalog.findAllSeeded().stream()
                .filter(restaurant -> email.equals(
                        catalog.ownerOf(restaurant.restaurant().getId())))
                .map(SeededRestaurant::restaurant)
                .map(this::restaurantResponse)
                .toList();
    }

    public synchronized List<RestaurantResponse> adminRestaurants() {
        return restaurants();
    }

    public synchronized List<MenuItemResponse> menu(
            String restaurantId, String email, UserRole role) {
        SeededRestaurant restaurant = catalog.findById(restaurantId);
        if (role == UserRole.RESTAURANT) {
            requireRestaurantOwnership(email, restaurantId);
        }
        return restaurant.menuItems().stream()
                .map(item -> menuItemResponse(item))
                .toList();
    }

    public synchronized RestaurantResponse createRestaurant(
            String ownerEmail, RestaurantRequest request) {
        requireFinite(request.x(), "x");
        requireFinite(request.y(), "y");
        SeededRestaurant created = catalog.create(
                ownerEmail, request.name().trim(),
                request.x(), request.y(), request.open());
        saveSnapshot();
        return restaurantResponse(created.restaurant());
    }

    public synchronized RestaurantResponse updateRestaurant(
            String email,
            String restaurantId,
            RestaurantRequest request) {
        requireRestaurantOwnership(email, restaurantId);
        requireFinite(request.x(), "x");
        requireFinite(request.y(), "y");
        RestaurantResponse result = restaurantResponse(catalog.update(
                restaurantId, request.name().trim(),
                request.x(), request.y(), request.open()).restaurant());
        saveSnapshot();
        return result;
    }

    public synchronized void deleteRestaurant(String email, String restaurantId) {
        requireRestaurantOwnership(email, restaurantId);
        if (domain.orders().stream().anyMatch(order ->
                order.getRestaurant().getId().equals(restaurantId))) {
            throw new ResourceConflictException(
                    "A restaurant with order history cannot be deleted");
        }
        catalog.delete(restaurantId);
        saveSnapshot();
    }

    public synchronized MenuItemResponse addMenuItem(
            String email, String restaurantId, MenuItemRequest request) {
        requireRestaurantOwnership(email, restaurantId);
        SeededMenuItem item = catalog.addMenuItem(
                restaurantId, request.name().trim(),
                request.price(), request.available());
        saveSnapshot();
        return menuItemResponse(item);
    }

    public synchronized MenuItemResponse updateMenuItem(
            String email,
            String restaurantId,
            String menuItemId,
            MenuItemRequest request) {
        requireRestaurantOwnership(email, restaurantId);
        if (!catalog.restaurantIdForMenuItem(menuItemId)
                .equals(restaurantId)) {
            throw new ResourceNotFoundException("Menu item not found");
        }
        SeededMenuItem item = catalog.updateMenuItem(
                restaurantId, menuItemId, request.name().trim(),
                request.price(), request.available());
        saveSnapshot();
        return menuItemResponse(item);
    }

    public synchronized void deleteMenuItem(
            String email, String restaurantId, String menuItemId) {
        requireRestaurantOwnership(email, restaurantId);
        if (!catalog.restaurantIdForMenuItem(menuItemId)
                .equals(restaurantId)) {
            throw new ResourceNotFoundException("Menu item not found");
        }
        catalog.deleteMenuItem(restaurantId, menuItemId);
        saveSnapshot();
    }

    public synchronized CartResponse cart(String customerEmail) {
        return cartResponse(customerEmail);
    }

    public synchronized CartResponse addCartItem(
            String customerEmail, String menuItemId, int quantity) {
        if (quantity < 1 || quantity > 99) {
            throw new IllegalArgumentException(
                    "quantity must be between 1 and 99");
        }
        SeededMenuItem item = catalog.findMenuItem(menuItemId);
        String restaurantId = catalog.restaurantIdForMenuItem(menuItemId);
        Restaurant restaurant = catalog.findById(restaurantId).restaurant();
        if (!restaurant.isOpen()) {
            throw new ResourceConflictException(
                    "This restaurant is currently closed");
        }
        if (!item.available()) {
            throw new ResourceConflictException(
                    "This menu item is currently unavailable");
        }
        LinkedHashMap<String, Integer> customerCart = carts.computeIfAbsent(
                customerEmail, ignored -> new LinkedHashMap<>());
        int nextQuantity = customerCart.getOrDefault(menuItemId, 0) + quantity;
        if (nextQuantity > 99) {
            throw new IllegalArgumentException(
                    "a cart line cannot exceed 99 items");
        }
        customerCart.put(menuItemId, nextQuantity);
        saveSnapshot();
        return cartResponse(customerEmail);
    }

    public synchronized CartResponse removeCartItem(
            String customerEmail, String menuItemId) {
        Map<String, Integer> customerCart = carts.get(customerEmail);
        if (customerCart == null || customerCart.remove(menuItemId) == null) {
            throw new ResourceNotFoundException(
                    "Cart item not found");
        }
        if (customerCart.isEmpty()) {
            carts.remove(customerEmail);
        }
        saveSnapshot();
        return cartResponse(customerEmail);
    }

    public synchronized DeliveryAddressResponse address(String customerEmail) {
        return addresses.containsKey(customerEmail)
                ? addressResponse(addresses.get(customerEmail))
                : throwNotFoundAddress();
    }

    public synchronized DeliveryAddressResponse saveAddress(
            String customerEmail, DeliveryAddressRequest request) {
        locationProjection.toLocalPlane(
                request.latitude(), request.longitude());
        AddressState saved = new AddressState(
                request.label().trim(),
                request.addressLine().trim(),
                request.city().trim(),
                request.postalCode() == null
                        ? "" : request.postalCode().trim(),
                request.latitude(),
                request.longitude());
        addresses.put(customerEmail, saved);
        saveSnapshot();
        return addressResponse(saved);
    }

    public synchronized CheckoutResponse checkout(String customerEmail) {
        LinkedHashMap<String, Integer> customerCart = carts.get(customerEmail);
        if (customerCart == null || customerCart.isEmpty()) {
            throw new ResourceConflictException(
                    "Add items to your cart before checkout");
        }
        AddressState address = addresses.get(customerEmail);
        if (address == null) {
            throw new ResourceConflictException(
                    "Save a delivery address before checkout");
        }

        CheckoutState existing = pendingCheckout(customerEmail);
        if (existing != null
                && existing.cartSnapshot().equals(customerCart)
                && existing.address().equals(address)) {
            return checkoutResponse(existing);
        }
        pendingCheckoutByCustomer.remove(customerEmail);

        Location customerLocation = locationProjection.toLocalPlane(
                address.latitude(), address.longitude());
        UserAccount account = userStore.findByEmail(customerEmail)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer account not found"));
        Customer customer = new Customer(
                account.email(), account.name(), customerLocation);
        Map<String, List<String>> itemsByRestaurant = new LinkedHashMap<>();
        Map<String, Double> subtotalByRestaurant = new LinkedHashMap<>();
        BigDecimal amount = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> line : customerCart.entrySet()) {
            SeededMenuItem item = catalog.findMenuItem(line.getKey());
            String restaurantId = catalog.restaurantIdForMenuItem(line.getKey());
            Restaurant restaurant = catalog.findById(restaurantId).restaurant();
            if (!restaurant.isOpen() || !item.available()) {
                throw new ResourceConflictException(
                        "A cart item or restaurant is no longer available");
            }
            List<String> restaurantItems = itemsByRestaurant.computeIfAbsent(
                    restaurantId, ignored -> new ArrayList<>());
            for (int count = 0; count < line.getValue(); count++) {
                restaurantItems.add(item.name());
            }
            double subtotal = item.price() * line.getValue();
            subtotalByRestaurant.merge(restaurantId, subtotal, Double::sum);
        }
        for (Map.Entry<String, Double> entry
                : subtotalByRestaurant.entrySet()) {
            Restaurant restaurant = catalog.findById(entry.getKey()).restaurant();
            List<String> items = itemsByRestaurant.get(entry.getKey());
            amount = amount.add(BigDecimal.valueOf(entry.getValue()));
            amount = amount.add(BigDecimal.valueOf(
                    domain.calculateDeliveryFee(
                            customer, restaurant, items, entry.getValue())));
        }
        long amountMinor = amount.setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2).longValueExact();
        String providerOrderId = UUID.randomUUID().toString();
        String orderNumber = "CHECKOUT-" + (checkouts.size() + 1);
        CheckoutState pending = new CheckoutState(
                providerOrderId,
                customerEmail,
                "PENDING",
                null,
                CURRENCY,
                domain.feeStrategyName(),
                amountMinor,
                orderNumber,
                LocalDateTime.now(),
                address,
                Map.copyOf(customerCart),
                copyItemMap(itemsByRestaurant),
                Map.copyOf(subtotalByRestaurant),
                List.of());
        checkouts.put(providerOrderId, pending);
        pendingCheckoutByCustomer.put(customerEmail, providerOrderId);
        saveSnapshot();
        return checkoutResponse(pending);
    }

    @Transactional
    public synchronized PaymentResponse simulatePayment(
            String customerEmail, String providerOrderId, String outcome) {
        CheckoutState checkout = ownedCheckout(customerEmail, providerOrderId);
        if (!"PENDING".equals(checkout.status())) {
            String requestedStatus = statusForOutcome(outcome);
            if (checkout.status().equals(requestedStatus)) {
                return paymentResponse(checkout);
            }
            throw new ResourceConflictException(
                    "This checkout already has a terminal payment outcome");
        }

        if ("FAILURE".equals(outcome) || "CANCELLED".equals(outcome)) {
            String status = "FAILURE".equals(outcome) ? "FAILED" : "CANCELLED";
            CheckoutState completed = withPaymentResult(
                    checkout, status,
                    "FAILURE".equals(outcome)
                            ? "Payment was declined in the local simulation"
                            : null,
                    List.of());
            checkouts.put(providerOrderId, completed);
            pendingCheckoutByCustomer.remove(customerEmail, providerOrderId);
            saveSnapshot();
            return paymentResponse(completed);
        }

        Location localLocation = locationProjection.toLocalPlane(
                checkout.address().latitude(), checkout.address().longitude());
        UserAccount account = userStore.findByEmail(customerEmail)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer account not found"));
        Customer customer = new Customer(
                account.email(), account.name(), localLocation);
        List<Order> createdOrders = new ArrayList<>();
        for (String restaurantId : checkout.itemsByRestaurant().keySet()) {
            if (!catalog.findById(restaurantId).restaurant().isOpen()) {
                throw new ResourceConflictException(
                        "A restaurant in this checkout is now closed");
            }
        }
        String currentFeeStrategy = domain.feeStrategyName();
        domain.setFeeStrategy(checkout.feeStrategy());
        try {
            for (Map.Entry<String, List<String>> entry
                    : checkout.itemsByRestaurant().entrySet()) {
                Restaurant restaurant = catalog.findById(
                        entry.getKey()).restaurant();
                Order order = domain.orderService()
                        .placeOrderWaitingForPartner(
                                customer,
                                restaurant,
                                entry.getValue(),
                                checkout.subtotalByRestaurant()
                                        .get(entry.getKey()));
                createdOrders.add(order);
                orderAddresses.put(order.getId(), checkout.address());
            }
        } finally {
            domain.setFeeStrategy(currentFeeStrategy);
        }
        List<String> orderIds = createdOrders.stream()
                .map(Order::getId)
                .toList();
        CheckoutState completed = withPaymentResult(
                checkout, "CAPTURED", null, orderIds);
        checkouts.put(providerOrderId, completed);
        pendingCheckoutByCustomer.remove(customerEmail, providerOrderId);
        clearCheckedOutItems(customerEmail, checkout.cartSnapshot());
        saveSnapshot();
        return paymentResponse(completed);
    }

    public synchronized List<OrderResponse> customerOrders(String customerEmail) {
        return domain.orders().stream()
                .filter(order -> customerEmail.equals(
                        order.getCustomer().getId()))
                .sorted(Comparator.comparing(
                        Order::getPlacedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::orderResponse)
                .toList();
    }

    public synchronized OrderResponse cancelOrder(
            String customerEmail, String orderId) {
        Order order = order(orderId);
        requireOrderOwner(customerEmail, order);
        domain.orderService().cancelOrder(orderId);
        saveSnapshot();
        return orderResponse(order);
    }

    public synchronized TrackingResponse tracking(
            String requester,
            UserRole role,
            String orderId) {
        Order order = order(orderId);
        requireTrackingAccess(requester, role, order);
        List<LocationPointState> path =
                trackingPaths.getOrDefault(orderId, List.of());
        LocationPointState current =
                path.isEmpty() ? null : path.get(path.size() - 1);
        AddressState destination = orderAddresses.get(orderId);
        String partnerName = order.getAssignedPartner() != null
                ? order.getAssignedPartner().getName()
                : order.getDeliveredBy() != null
                        ? order.getDeliveredBy().getName() : null;
        return new TrackingResponse(
                order.getId(),
                partnerName,
                current == null ? null : pointResponse(current),
                path.stream().map(this::pointResponse).toList(),
                destination == null ? null : destination.latitude(),
                destination == null ? null : destination.longitude());
    }

    public synchronized LocationPointResponse shareLocation(
            String partnerEmail,
            String orderId,
            double latitude,
            double longitude) {
        Order order = order(orderId);
        DeliveryPartner partner = domain.partnerForEmail(partnerEmail);
        if (order.getAssignedPartner() != partner) {
            throw new ResourceNotFoundException("Order not found");
        }
        if (order.getStatus() != OrderStatus.ASSIGNED
                && order.getStatus() != OrderStatus.PICKED_UP
                && order.getStatus() != OrderStatus.DELAYED) {
            throw new ResourceConflictException(
                    "Location sharing is only available for active deliveries");
        }
        locationProjection.toLocalPlane(latitude, longitude);
        LocationPointState point = new LocationPointState(
                latitude, longitude, LocalDateTime.now().toString());
        List<LocationPointState> path = trackingPaths.computeIfAbsent(
                orderId, ignored -> new ArrayList<>());
        path.add(point);
        if (path.size() > MAX_TRACKING_POINTS) {
            path.remove(0);
        }
        saveSnapshot();
        LocationPointResponse response = pointResponse(point);
        messagingTemplate.getObject().convertAndSend(
                "/topic/orders/" + orderId + "/location", response);
        return response;
    }

    public synchronized List<PartnerResponse> partners() {
        return domain.partners().stream()
                .map(this::partnerResponse)
                .toList();
    }

    public synchronized PartnerResponse partner(String email) {
        return partnerResponse(domain.partnerForEmail(email));
    }

    public synchronized List<OrderResponse> partnerOrders(String email) {
        DeliveryPartner partner = domain.partnerForEmail(email);
        return domain.orders().stream()
                .filter(order -> order.getAssignedPartner() == partner
                        || order.getDeliveredBy() == partner)
                .sorted(Comparator.comparing(
                        Order::getPlacedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::orderResponse)
                .toList();
    }

    public synchronized PartnerResponse updatePartnerStatus(
            String email, String status) {
        PartnerStatus parsed = PartnerStatus.valueOf(status);
        domain.setPartnerStatus(email, parsed);
        saveSnapshot();
        return partnerResponse(domain.partnerForEmail(email));
    }

    public synchronized PartnerResponse updatePartnerStatusByAdmin(
            String partnerId, String status) {
        String email = domain.emailForPartnerId(partnerId);
        if (email == null) {
            throw new ResourceNotFoundException("Delivery partner not found");
        }
        return updatePartnerStatus(email, status);
    }

    public synchronized List<OrderResponse> partnerOrderTransition(
            String email, String orderId, String status) {
        Order order = order(orderId);
        domain.handlePartnerTransition(
                email, orderId, OrderStatus.valueOf(status));
        saveSnapshot();
        return partnerOrders(email);
    }

    public synchronized List<OrderResponse> restaurantOrders(String email) {
        Set<String> restaurantIds = catalog.findAllSeeded().stream()
                .filter(restaurant -> email.equals(
                        catalog.ownerOf(restaurant.restaurant().getId())))
                .map(restaurant -> restaurant.restaurant().getId())
                .collect(Collectors.toSet());
        return domain.orders().stream()
                .filter(order -> restaurantIds.contains(
                        order.getRestaurant().getId()))
                .sorted(Comparator.comparing(
                        Order::getPlacedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::orderResponse)
                .toList();
    }

    public synchronized List<OrderResponse> adminOrders() {
        return domain.orders().stream()
                .sorted(Comparator.comparing(
                        Order::getPlacedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::orderResponse)
                .toList();
    }

    public synchronized List<AdminPaymentResponse> adminPayments() {
        return checkouts.values().stream()
                .map(checkout -> new AdminPaymentResponse(
                        checkout.providerOrderId(),
                        checkout.orderNumber(),
                        checkout.status(),
                        checkout.amount(),
                        checkout.currency(),
                        checkout.failureDescription(),
                        checkout.createdAt(),
                        checkout.orderIds()))
                .toList();
    }

    public synchronized List<CustomerSummaryResponse> adminCustomers() {
        return userStore.snapshot().values().stream()
                .filter(account -> account.role() == UserRole.CUSTOMER)
                .map(account -> new CustomerSummaryResponse(
                        account.email(), account.name()))
                .sorted(Comparator.comparing(
                        CustomerSummaryResponse::email))
                .toList();
    }

    public synchronized Map<String, String> adminSettings() {
        return Map.of(
                "allocationStrategy", domain.allocationStrategyName(),
                "feeStrategy", domain.feeStrategyName(),
                "locationCity", originCity,
                "allocationStrategies",
                "NEAREST,CAPACITY,BALANCED_SCORE",
                "feeStrategies",
                "DISTANCE_BASED,FLAT_RATE,FREE_ABOVE_THRESHOLD,PEAK_HOUR");
    }

    public synchronized PaymentResponse paymentForOrder(
            String customerEmail, String orderId) {
        Order order = order(orderId);
        requireOrderOwner(customerEmail, order);
        return checkouts.values().stream()
                .filter(checkout -> checkout.orderIds().contains(orderId))
                .findFirst()
                .map(this::paymentResponse)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payment record not found"));
    }

    public synchronized AdminOverviewResponse adminOverview() {
        Map<UserRole, Long> counts = userStore.snapshot().values().stream()
                .collect(Collectors.groupingBy(
                        UserAccount::role, Collectors.counting()));
        return new AdminOverviewResponse(
                counts.getOrDefault(UserRole.CUSTOMER, 0L),
                catalog.findAllSeeded().size(),
                counts.getOrDefault(UserRole.DELIVERY_PARTNER, 0L),
                domain.orders().size());
    }

    public synchronized void updateAllocationStrategy(String strategy) {
        domain.setAllocationStrategy(strategy);
        saveSnapshot();
    }

    public synchronized void updateFeeStrategy(String strategy) {
        domain.setFeeStrategy(strategy);
        saveSnapshot();
    }

    public synchronized boolean canAccessOrder(
            String requester, UserRole role, String orderId) {
        try {
            requireTrackingAccess(requester, role, order(orderId));
            return true;
        } catch (ResourceNotFoundException | AccessDeniedException exception) {
            return false;
        }
    }

    @Scheduled(fixedDelayString = "${app.delay-monitor.interval-ms}")
    public synchronized void monitorDelays() {
        var report = domain.delayMonitorService().handleDelays();
        if (report.reassignedCount() > 0
                || report.markedDelayedCount() > 0
                || report.failedReassignmentCount() > 0) {
            saveSnapshot();
        }
    }

    private void restore(ApplicationSnapshot snapshot) {
        userStore.restore(snapshot.users());
        catalog.restore(snapshot.restaurants());
        addresses.putAll(snapshot.addresses());
        snapshot.carts().forEach((email, lines) -> {
            LinkedHashMap<String, Integer> cart = new LinkedHashMap<>();
            lines.forEach(line -> cart.put(
                    line.menuItemId(), line.quantity()));
            carts.put(email, cart);
        });
        snapshot.checkouts().forEach((providerOrderId, checkout) ->
                checkouts.put(providerOrderId,
                        checkout.feeStrategy() == null
                                ? withFeeStrategy(
                                        checkout, snapshot.feeStrategy())
                                : checkout));
        pendingCheckoutByCustomer.putAll(
                snapshot.pendingCheckoutByCustomer());
        trackingPaths.putAll(snapshot.trackingPaths());
        orderAddresses.putAll(snapshot.orderAddresses());
        domain.restoreStrategies(
                snapshot.allocationStrategy(), snapshot.feeStrategy());
    }

    private CheckoutState withFeeStrategy(
            CheckoutState checkout, String feeStrategy) {
        return new CheckoutState(
                checkout.providerOrderId(),
                checkout.customerEmail(),
                checkout.status(),
                checkout.failureDescription(),
                checkout.currency(),
                feeStrategy,
                checkout.amount(),
                checkout.orderNumber(),
                checkout.createdAt(),
                checkout.address(),
                checkout.cartSnapshot(),
                checkout.itemsByRestaurant(),
                checkout.subtotalByRestaurant(),
                checkout.orderIds());
    }

    private PartnerStatus storedPartnerStatus(String email) {
        return persistence.load()
                .map(ApplicationSnapshot::partnerStatuses)
                .map(statuses -> statuses.getOrDefault(
                        email, PartnerStatus.AVAILABLE))
                .orElse(PartnerStatus.AVAILABLE);
    }

    private void saveSnapshot() {
        List<OrderState> orderStates = domain.orders().stream()
                .map(this::orderState)
                .toList();
        Map<String, List<CartLineState>> storedCarts = new HashMap<>();
        carts.forEach((email, cart) -> storedCarts.put(
                email,
                cart.entrySet().stream()
                        .map(entry -> new CartLineState(
                                entry.getKey(), entry.getValue()))
                        .toList()));
        persistence.save(new ApplicationSnapshot(
                userStore.snapshot(),
                catalog.snapshot(),
                Map.copyOf(addresses),
                storedCarts,
                Map.copyOf(checkouts),
                Map.copyOf(pendingCheckoutByCustomer),
                orderStates,
                domain.partnerStatuses(),
                copyTrackingPaths(),
                Map.copyOf(orderAddresses),
                domain.allocationStrategyName(),
                domain.feeStrategyName(),
                ApplicationSnapshot.CURRENT_SCHEMA_VERSION));
    }

    private Map<String, List<LocationPointState>> copyTrackingPaths() {
        Map<String, List<LocationPointState>> copy = new HashMap<>();
        trackingPaths.forEach((orderId, path) ->
                copy.put(orderId, List.copyOf(path)));
        return copy;
    }

    private OrderState orderState(Order order) {
        LocationPointState destination = null;
        AddressState address = orderAddresses.get(order.getId());
        if (address != null) {
            destination = new LocationPointState(
                    address.latitude(), address.longitude(), null);
        }
        DeliveryPartner assigned = order.getAssignedPartner();
        DeliveryPartner delivered = order.getDeliveredBy();
        String assignedEmail = assigned == null ? null
                : domain.emailForPartnerId(assigned.getId());
        String deliveredEmail = delivered == null ? null
                : domain.emailForPartnerId(delivered.getId());
        Restaurant restaurant = order.getRestaurant();
        return new OrderState(
                order.getId(),
                order.getCustomer().getId(),
                order.getCustomer().getName(),
                order.getCustomer().getLocation().getX(),
                order.getCustomer().getLocation().getY(),
                destination == null ? 0 : destination.latitude(),
                destination == null ? 0 : destination.longitude(),
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getLocation().getX(),
                restaurant.getLocation().getY(),
                restaurant.isOpen(),
                order.getItems(),
                order.getTotalAmount(),
                order.getFee(),
                order.getStatus(),
                assignedEmail,
                deliveredEmail,
                order.getPlacedAt(),
                order.getExpectedBy(),
                order.getDeliveredAt());
    }

    private CheckoutResponse checkoutResponse(CheckoutState checkout) {
        return new CheckoutResponse(
                PAYMENT_MODE,
                checkout.amount(),
                checkout.currency(),
                checkout.orderNumber(),
                checkout.providerOrderId());
    }

    private PaymentResponse paymentResponse(CheckoutState checkout) {
        return new PaymentResponse(
                checkout.status(),
                checkout.failureDescription(),
                checkout.orderIds());
    }

    private CheckoutState withPaymentResult(
            CheckoutState checkout,
            String status,
            String failureDescription,
            List<String> orderIds) {
        return new CheckoutState(
                checkout.providerOrderId(),
                checkout.customerEmail(),
                status,
                failureDescription,
                checkout.currency(),
                checkout.feeStrategy(),
                checkout.amount(),
                checkout.orderNumber(),
                checkout.createdAt(),
                checkout.address(),
                checkout.cartSnapshot(),
                checkout.itemsByRestaurant(),
                checkout.subtotalByRestaurant(),
                orderIds);
    }

    private CheckoutState pendingCheckout(String customerEmail) {
        String providerOrderId = pendingCheckoutByCustomer.get(customerEmail);
        if (providerOrderId == null) {
            return null;
        }
        CheckoutState checkout = checkouts.get(providerOrderId);
        if (checkout == null || !"PENDING".equals(checkout.status())) {
            pendingCheckoutByCustomer.remove(customerEmail);
            return null;
        }
        return checkout;
    }

    private CheckoutState ownedCheckout(
            String customerEmail, String providerOrderId) {
        CheckoutState checkout = checkouts.get(providerOrderId);
        if (checkout == null || !customerEmail.equals(checkout.customerEmail())) {
            throw new ResourceNotFoundException("Payment checkout not found");
        }
        return checkout;
    }

    private void clearCheckedOutItems(
            String customerEmail, Map<String, Integer> checkedOutCart) {
        LinkedHashMap<String, Integer> currentCart = carts.get(customerEmail);
        if (currentCart == null) {
            return;
        }
        checkedOutCart.forEach((itemId, checkedQuantity) -> {
            Integer currentQuantity = currentCart.get(itemId);
            if (currentQuantity != null) {
                if (currentQuantity <= checkedQuantity) {
                    currentCart.remove(itemId);
                } else {
                    currentCart.put(itemId, currentQuantity - checkedQuantity);
                }
            }
        });
        if (currentCart.isEmpty()) {
            carts.remove(customerEmail);
        }
    }

    private CartResponse cartResponse(String customerEmail) {
        Map<String, Integer> currentCart = carts.getOrDefault(
                customerEmail, new LinkedHashMap<>());
        List<CartResponse.Item> items = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> line : currentCart.entrySet()) {
            SeededMenuItem item = catalog.findMenuItem(line.getKey());
            String restaurantId = catalog.restaurantIdForMenuItem(line.getKey());
            items.add(new CartResponse.Item(
                    item.id(),
                    restaurantId,
                    item.name(),
                    item.price(),
                    line.getValue()));
            subtotal = subtotal.add(
                    BigDecimal.valueOf(item.price())
                            .multiply(BigDecimal.valueOf(line.getValue())));
        }
        return new CartResponse(
                List.copyOf(items),
                subtotal.setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    private RestaurantResponse restaurantResponse(Restaurant restaurant) {
        return new RestaurantResponse(
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getLocation().getX(),
                restaurant.getLocation().getY(),
                restaurant.isOpen());
    }

    private MenuItemResponse menuItemResponse(SeededMenuItem item) {
        return new MenuItemResponse(
                item.id(), item.name(), item.price(), item.available());
    }

    private OrderResponse orderResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getId(),
                order.getStatus().name(),
                order.getTotalAmount(),
                order.getFee(),
                order.getPlacedAt(),
                order.getAssignedPartner() == null
                        ? null : order.getAssignedPartner().getId(),
                order.getRestaurant().getId(),
                order.getRestaurant().getName(),
                order.getCustomer().getId());
    }

    private PartnerResponse partnerResponse(DeliveryPartner partner) {
        return new PartnerResponse(
                partner.getId(),
                partner.getName(),
                partner.getCategory().name(),
                partner.getRating(),
                partner.getStatus().name());
    }

    private DeliveryAddressResponse addressResponse(AddressState address) {
        return new DeliveryAddressResponse(
                address.label(),
                address.addressLine(),
                address.city(),
                address.postalCode(),
                address.latitude(),
                address.longitude());
    }

    private LocationPointResponse pointResponse(LocationPointState point) {
        return new LocationPointResponse(
                point.latitude(), point.longitude(), point.recordedAt());
    }

    private Order order(String orderId) {
        try {
            return domain.orderService().getOrder(orderId);
        } catch (OrderNotFoundException exception) {
            throw new ResourceNotFoundException("Order not found");
        }
    }

    private void requireOrderOwner(String email, Order order) {
        if (!email.equals(order.getCustomer().getId())) {
            throw new ResourceNotFoundException("Order not found");
        }
    }

    private void requireTrackingAccess(
            String email, UserRole role, Order order) {
        boolean allowed = switch (role) {
            case CUSTOMER -> email.equals(order.getCustomer().getId());
            case DELIVERY_PARTNER -> {
                String assignedEmail = order.getAssignedPartner() == null
                        ? null : domain.emailForPartnerId(
                                order.getAssignedPartner().getId());
                String deliveredEmail = order.getDeliveredBy() == null
                        ? null : domain.emailForPartnerId(
                                order.getDeliveredBy().getId());
                yield email.equals(assignedEmail)
                        || email.equals(deliveredEmail);
            }
            case RESTAURANT -> email.equals(
                    catalog.ownerOf(order.getRestaurant().getId()));
            case ADMIN -> true;
        };
        if (!allowed) {
            throw new ResourceNotFoundException("Order not found");
        }
    }

    private void requireRestaurantOwnership(
            String email, String restaurantId) {
        String owner = catalog.ownerOf(restaurantId);
        if (!email.equals(owner)) {
            throw new AccessDeniedException(
                    "Restaurant account does not own this resource");
        }
    }

    private static void requireFinite(double coordinate, String name) {
        if (!Double.isFinite(coordinate)) {
            throw new IllegalArgumentException(
                    name + " must be a finite number");
        }
    }

    private static String statusForOutcome(String outcome) {
        return switch (outcome) {
            case "SUCCESS" -> "CAPTURED";
            case "FAILURE" -> "FAILED";
            case "CANCELLED" -> "CANCELLED";
            default -> throw new IllegalArgumentException(
                    "Unsupported payment outcome");
        };
    }

    private static Map<String, List<String>> copyItemMap(
            Map<String, List<String>> source) {
        Map<String, List<String>> copy = new LinkedHashMap<>();
        source.forEach((restaurantId, items) ->
                copy.put(restaurantId, List.copyOf(items)));
        return Map.copyOf(copy);
    }

    private static DeliveryAddressResponse throwNotFoundAddress() {
        throw new ResourceNotFoundException(
                "No delivery address has been saved");
    }
}
