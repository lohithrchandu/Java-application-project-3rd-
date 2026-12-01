import allocation.BalancedScoreAllocation;
import allocation.CapacityBasedAllocation;
import allocation.NearestPartnerAllocation;
import enums.OrderStatus;
import enums.PartnerStatus;
import exceptions.InvalidOrderStateException;
import exceptions.NoPartnerAvailableException;
import fees.DistanceBasedFee;
import fees.FlatRateFee;
import fees.FreeAboveThresholdFee;
import fees.PeakHourFee;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import models.Customer;
import models.DeliveryPartner;
import models.Location;
import models.Order;
import models.PartnerCategory;
import models.Restaurant;
import services.AllocationService;
import services.DelayMonitorService;
import services.DelayReport;
import services.DeliveryFeeCalculator;
import services.OrderService;
import services.PartnerService;
import services.ReassignmentService;
import utils.DistanceCalculator;
import utils.FakeTimeProvider;

/**
 * Runs deterministic demonstrations of the food delivery services.
 */
public final class Main {
    private static final LocalDateTime START_TIME =
            LocalDateTime.of(2026, 11, 28, 12, 0);
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private Main() {
    }

    /**
     * Runs the seven food delivery demonstration scenarios.
     *
     * @param args command-line arguments, which are not used
     */
    public static void main(String[] args) {
        scenarioNormalOrder();
        scenarioFeeStrategySwap();
        scenarioAllocationStrategySwap();
        scenarioCancellation();
        scenarioPartnerOffline();
        scenarioDelays();
        scenarioNoPartnerAvailable();
        System.out.println();
        System.out.println("Demo finished.");
    }

    private static void scenarioNormalOrder() {
        DemoSystem system = createSystem();
        DeliveryPartner partner = registerPartner(
                system, "P-NORMAL", "Mina", pizzaHouse().getLocation(),
                PartnerCategory.BIKE, 4.7);

        printHeading(
                "1. Normal order",
                "A menu order is priced, assigned, delivered, and frees its partner.");
        Order order = placeMenuOrder(
                system, huda(), pizzaHouse(),
                "Margherita Pizza", "Garlic Bread");
        printStep("Huda orders Margherita Pizza and Garlic Bread from Pizza House.");
        printStep("The delivery fee is " + money(order.getFee())
                + ", and the order is assigned to " + partner.getName() + ".");
        system.orderService.markPickedUp(order.getId());
        printStep(partner.getName() + " picks up the order.");
        system.orderService.markDelivered(order.getId());
        printStep("The order is delivered; " + partner.getName()
                + " has " + partner.getCurrentOrders().size()
                + " active orders and is free again.");
    }

    private static void scenarioFeeStrategySwap() {
        DemoSystem system = createSystem();
        registerPartner(
                system, "P-FEES", "Nikhil", burgerKing().getLocation(),
                PartnerCategory.PREMIUM, 4.8);

        Order belowThreshold = placeMenuOrder(
                system, ayesha(), burgerKing(), "Veg Burger", "French Fries");
        Order aboveThreshold = placeMenuOrder(
                system, priya(), sweetTreats(), "Chocolate Cake", "Ice Cream");
        double distanceKm = DistanceCalculator.distance(
                belowThreshold.getRestaurant().getLocation(),
                belowThreshold.getCustomer().getLocation());
        double aboveThresholdDistanceKm = DistanceCalculator.distance(
                aboveThreshold.getRestaurant().getLocation(),
                aboveThreshold.getCustomer().getLocation());

        printHeading(
                "2. Fee strategy swap",
                "The same distance is priced in different ways, including the free-delivery threshold and peak-hour boundary.");
        printStep("The below-threshold order totals "
                + money(belowThreshold.getTotalAmount())
                + "; the Sweet Treats order totals "
                + money(aboveThreshold.getTotalAmount()) + ".");
        printStep("The below-threshold delivery is " + number(distanceKm)
                + " km; the Sweet Treats delivery is "
                + number(aboveThresholdDistanceKm) + " km.");
        System.out.printf(
                Locale.ROOT, "  %-43s %12s%n",
                "Fee method", "Delivery fee");
        System.out.printf(
                Locale.ROOT, "  %-43s %12s%n",
                "Below threshold / distance-based",
                money(calculateWith(system, new DistanceBasedFee(),
                        belowThreshold, distanceKm)));
        System.out.printf(
                Locale.ROOT, "  %-43s %12s%n",
                "Below threshold / flat rate",
                money(calculateWith(system, new FlatRateFee(),
                        belowThreshold, distanceKm)));
        System.out.printf(
                Locale.ROOT, "  %-43s %12s%n",
                "Below threshold / free-delivery offer",
                money(calculateWith(system, new FreeAboveThresholdFee(),
                        belowThreshold, distanceKm)));

        system.timeProvider.setTime(
                LocalDateTime.of(2026, 11, 28, 17, 59));
        system.feeCalculator.setStrategy(new PeakHourFee());
        double beforePeak = system.feeCalculator.calculate(
                belowThreshold, distanceKm);
        System.out.printf(
                Locale.ROOT, "  %-43s %12s%n",
                "Peak-hour fee at 17:59",
                money(beforePeak));

        system.timeProvider.setTime(
                LocalDateTime.of(2026, 11, 28, 18, 0));
        double atPeak = system.feeCalculator.calculate(
                belowThreshold, distanceKm);
        System.out.printf(
                Locale.ROOT, "  %-43s %12s%n",
                "Peak-hour fee at 18:00",
                money(atPeak));
        System.out.printf(
                Locale.ROOT, "  %-43s %12s%n",
                "Above threshold / free-delivery offer",
                money(calculateWith(system, new FreeAboveThresholdFee(),
                        aboveThreshold, aboveThresholdDistanceKm)));
    }

    private static void scenarioAllocationStrategySwap() {
        DemoSystem system = createSystem();
        Restaurant restaurant = spiceGarden();
        DeliveryPartner nearestPartner = createPartner(
                "P-NEAR", "Partner A", new Location(1.0, 5.0),
                PartnerCategory.BIKE, 1.0);
        DeliveryPartner highCapacityPartner = createPartner(
                "P-CAPACITY", "Partner B", new Location(10.0, 5.0),
                PartnerCategory.PREMIUM, 0.0);
        DeliveryPartner balancedPartner = createPartner(
                "P-BALANCED", "Partner C", new Location(3.0, 5.0),
                PartnerCategory.SCOOTER, 5.0);
        seedPartnerLoad(nearestPartner,
                nearestPartner.getCategory().getMaxCapacity() - 1);
        seedPartnerLoad(balancedPartner,
                balancedPartner.getCategory().getMaxCapacity() - 1);
        system.partnerService.registerPartner(nearestPartner);
        system.partnerService.registerPartner(highCapacityPartner);
        system.partnerService.registerPartner(balancedPartner);

        Order comparisonOrder = new Order(
                "DEMO-ALLOCATION-COMPARISON", priya(), restaurant,
                List.of("Paneer Biryani", "Butter Naan"), 460.0);
        List<DeliveryPartner> eligible = system.allocationService
                .getEligiblePartners(comparisonOrder, Set.of());

        DeliveryPartner nearestChoice = new NearestPartnerAllocation()
                .allocate(comparisonOrder, eligible).orElseThrow();
        DeliveryPartner capacityChoice = new CapacityBasedAllocation()
                .allocate(comparisonOrder, eligible).orElseThrow();
        DeliveryPartner balancedChoice = new BalancedScoreAllocation()
                .allocate(comparisonOrder, eligible).orElseThrow();

        printHeading(
                "3. Allocation strategy swap",
                "Three strategies compare distance, spare capacity, and a balanced score without booking the comparison order.");
        printPartnerDetails(nearestPartner, restaurant);
        printPartnerDetails(highCapacityPartner, restaurant);
        printPartnerDetails(balancedPartner, restaurant);
        printStep("Nearest chooses " + nearestChoice.getName()
                + " because this partner is closest to the restaurant.");
        printStep("Capacity-based chooses " + capacityChoice.getName()
                + " because this partner has the most spare order spaces.");
        printStep("Balanced scoring chooses " + balancedChoice.getName()
                + " because its distance, workload, and rating combine best.");

        system.allocationService.setStrategy(new BalancedScoreAllocation());
        Order bookedOrder = placeMenuOrder(
                system, priya(), restaurant,
                "Paneer Biryani", "Butter Naan");
        printStep("For a real order, the service uses balanced scoring and books "
                + bookedOrder.getAssignedPartner().getName() + ".");
    }

    private static void scenarioCancellation() {
        DemoSystem system = createSystem();
        DeliveryPartner partner = registerPartner(
                system, "P-CANCEL", "Ravi", burgerKing().getLocation(),
                PartnerCategory.BIKE, 4.4);

        printHeading(
                "4. Cancellation",
                "Cancelling before pickup frees the courier; cancelling after delivery is refused.");
        Order cancelledOrder = placeMenuOrder(
                system, rahul(), burgerKing(),
                "Veg Burger", "French Fries");
        system.orderService.cancelOrder(cancelledOrder.getId());
        printStep("Rahul cancels before pickup; " + partner.getName()
                + " now has " + partner.getCurrentOrders().size()
                + " active orders.");

        Order deliveredOrder = placeMenuOrder(
                system, arjun(), burgerKing(),
                "Veg Burger", "French Fries");
        system.orderService.markPickedUp(deliveredOrder.getId());
        system.orderService.markDelivered(deliveredOrder.getId());
        printStep("Arjun's second order is picked up and delivered.");
        try {
            system.orderService.cancelOrder(deliveredOrder.getId());
        } catch (InvalidOrderStateException exception) {
            printStep("The cancellation request is refused: \""
                    + exception.getMessage()
                    + "\" (the order was already delivered, so it cannot be cancelled).");
        }
    }

    private static void scenarioPartnerOffline() {
        DemoSystem replacementSystem = createSystem();
        Restaurant restaurant = spiceGarden();
        DeliveryPartner partnerA = registerPartner(
                replacementSystem, "P-OFFLINE-A", "Partner A",
                restaurant.getLocation(), PartnerCategory.BIKE, 4.6);
        DeliveryPartner partnerB = registerPartner(
                replacementSystem, "P-OFFLINE-B", "Partner B",
                new Location(3.0, 5.0), PartnerCategory.SCOOTER, 4.8);
        Order reassignedOrder = placeMenuOrder(
                replacementSystem, huda(), restaurant,
                "Paneer Biryani", "Butter Naan");

        printHeading(
                "5. Partner goes offline",
                "An order moves to another courier when possible, and waits safely when none is available.");
        printStep("Before the change, the order belongs to "
                + reassignedOrder.getAssignedPartner().getName() + ".");
        replacementSystem.partnerService.goOffline(partnerA.getId());
        printStep("Partner A goes offline; the order moves to "
                + reassignedOrder.getAssignedPartner().getName() + ".");

        DemoSystem returnSystem = createSystem();
        Restaurant returnRestaurant = pizzaHouse();
        DeliveryPartner returningPartner = registerPartner(
                returnSystem, "P-RETURN", "Partner C",
                returnRestaurant.getLocation(), PartnerCategory.BIKE, 4.5);
        Order waitingOrder = placeMenuOrder(
                returnSystem, ayesha(), returnRestaurant,
                "Margherita Pizza", "Garlic Bread");
        returnSystem.partnerService.goOffline(returningPartner.getId());
        printStep("With no replacement available, the order remains in the "
                + "waiting-for-a-replacement state with "
                + returningPartner.getName() + ".");
        returnSystem.partnerService.goOnline(returningPartner.getId());
        printStep(returningPartner.getName()
                + " comes back online, and the same order is active with that partner again.");
    }

    private static void scenarioDelays() {
        DemoSystem system = createSystem();
        Restaurant restaurant = sushiWorld();
        DeliveryPartner firstPartner = registerPartner(
                system, "P-DELAY-A", "Partner A", restaurant.getLocation(),
                PartnerCategory.PREMIUM, 4.6);
        DeliveryPartner replacement = registerPartner(
                system, "P-DELAY-B", "Partner B",
                new Location(7.0, 5.0), PartnerCategory.PREMIUM, 4.8);
        Order lateAssignedOrder = placeMenuOrder(
                system, priya(), restaurant,
                "California Roll", "Miso Soup");
        Order latePickedUpOrder = placeMenuOrder(
                system, arjun(), restaurant,
                "California Roll", "Miso Soup");
        system.orderService.markPickedUp(latePickedUpOrder.getId());
        system.timeProvider.setTime(
                lateAssignedOrder.getExpectedBy().plusMinutes(1));

        printHeading(
                "6. Delays",
                "A late assigned order is reassigned, while a late picked-up order is marked late and then delivered.");
        printStep("The clock is now " + time(system.timeProvider.now())
                + ", after both orders' expected delivery times.");
        DelayReport report = system.delayMonitorService.handleDelays();
        System.out.printf(
                Locale.ROOT,
                "  Delay summary (reassigned / marked late / no replacement): %d / %d / %d%n",
                report.reassignedCount(),
                report.markedDelayedCount(),
                report.failedReassignmentCount());
        printStep("The assigned order moves from " + firstPartner.getName()
                + " to " + lateAssignedOrder.getAssignedPartner().getName()
                + "; the picked-up order is marked as delayed.");
        system.orderService.markDelivered(latePickedUpOrder.getId());
        printStep("The late picked-up order is delivered.");
        printStep(replacement.getName()
                + " now carries the reassigned order.");
    }

    private static void scenarioNoPartnerAvailable() {
        DemoSystem system = createSystem();
        Restaurant restaurant = sweetTreats();

        printHeading(
                "7. No partner available",
                "An order remains waiting when no courier is registered, then is assigned automatically when one joins.");
        try {
            placeMenuOrder(
                    system, huda(), restaurant,
                    "Chocolate Cake", "Ice Cream");
        } catch (NoPartnerAvailableException exception) {
            Order waitingOrder = system.orderService
                    .getOrdersByStatus(OrderStatus.PLACED).get(0);
            printStep("The system could not find a courier: "
                    + exception.getMessage() + ".");
            printStep("The order stays waiting until a courier is registered.");
            DeliveryPartner partner = registerPartner(
                    system, "P-LATE", "Sam",
                    restaurant.getLocation(), PartnerCategory.PREMIUM, 4.7);
            printStep("After " + partner.getName()
                    + " joins, the waiting order is automatically assigned to "
                    + waitingOrder.getAssignedPartner().getName() + ".");
        }
    }

    private static DemoSystem createSystem() {
        FakeTimeProvider timeProvider = new FakeTimeProvider(START_TIME);
        AllocationService allocationService = new AllocationService(
                List.of(), new NearestPartnerAllocation());
        DeliveryFeeCalculator feeCalculator = new DeliveryFeeCalculator(
                new DistanceBasedFee(), timeProvider);
        OrderService orderService = new OrderService(
                allocationService, feeCalculator, timeProvider);
        ReassignmentService reassignmentService =
                new ReassignmentService(orderService);
        DelayMonitorService delayMonitorService =
                new DelayMonitorService(orderService, timeProvider);
        PartnerService partnerService = new PartnerService(
                allocationService, reassignmentService, orderService);
        return new DemoSystem(
                timeProvider, allocationService, feeCalculator,
                orderService, delayMonitorService, partnerService);
    }

    private static DeliveryPartner registerPartner(
            DemoSystem system, String id, String name, Location location,
            PartnerCategory category, double rating) {
        DeliveryPartner partner = createPartner(
                id, name, location, category, rating);
        system.partnerService.registerPartner(partner);
        return partner;
    }

    private static DeliveryPartner createPartner(
            String id, String name, Location location,
            PartnerCategory category, double rating) {
        return new DeliveryPartner(
                id, name, location, category, PartnerStatus.AVAILABLE, rating);
    }

    private static void seedPartnerLoad(
            DeliveryPartner partner, int numberOfOrders) {
        for (int i = 1; i <= numberOfOrders; i++) {
            Order existingOrder = new Order(
                    "DEMO-LOAD-" + partner.getId() + "-" + i,
                    huda(), spiceGarden(), List.of("Paneer Biryani"), 400.0);
            existingOrder.setAssignedPartner(partner);
            existingOrder.setStatus(OrderStatus.ASSIGNED);
            partner.addOrder(existingOrder);
        }
    }

    private static Order placeMenuOrder(
            DemoSystem system, Customer customer, Restaurant restaurant,
            String... items) {
        return system.orderService.placeOrder(
                customer, restaurant, List.of(items));
    }

    private static double calculateWith(
            DemoSystem system, fees.DeliveryFeeStrategy strategy,
            Order order, double distanceKm) {
        system.feeCalculator.setStrategy(strategy);
        return system.feeCalculator.calculate(order, distanceKm);
    }

    private static void printPartnerDetails(
            DeliveryPartner partner, Restaurant restaurant) {
        double distance = DistanceCalculator.distance(
                partner.getLocation(), restaurant.getLocation());
        PartnerCategory category = partner.getCategory();
        System.out.printf(
                Locale.ROOT,
                "  %s: %.1f km away, %s, load %d/%d, range %.0f km, speed %.0f km/h, rating %.1f%n",
                partner.getName(),
                distance,
                categoryDescription(category),
                partner.getCurrentOrders().size(),
                category.getMaxCapacity(),
                category.getMaxRangeKm(),
                category.getSpeedKmph(),
                partner.getRating());
    }

    private static String categoryDescription(PartnerCategory category) {
        if (category == PartnerCategory.BIKE) {
            return "bike courier";
        }
        if (category == PartnerCategory.SCOOTER) {
            return "scooter courier";
        }
        if (category == PartnerCategory.BICYCLE) {
            return "bicycle courier";
        }
        return "premium courier";
    }

    private static void printHeading(String heading, String explanation) {
        System.out.println();
        System.out.println("=== " + heading + " ===");
        printStep(explanation);
    }

    private static void printStep(String message) {
        System.out.println("  " + message);
    }

    private static String money(double amount) {
        return String.format(Locale.ROOT, "Rs %.2f", amount);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String time(LocalDateTime value) {
        return TIME_FORMAT.format(value);
    }

    private static Customer huda() {
        return new Customer("C-HUDA", "Huda", new Location(3.0, 4.0));
    }

    private static Customer ayesha() {
        return new Customer("C-AYESHA", "Ayesha", new Location(2.0, 0.0));
    }

    private static Customer rahul() {
        return new Customer("C-RAHUL", "Rahul", new Location(0.0, 5.0));
    }

    private static Customer priya() {
        return new Customer("C-PRIYA", "Priya", new Location(2.0, 1.0));
    }

    private static Customer arjun() {
        return new Customer("C-ARJUN", "Arjun", new Location(7.0, 5.0));
    }

    private static Restaurant pizzaHouse() {
        return new Restaurant(
                "R-PIZZA", "Pizza House", new Location(0.0, 0.0), true,
                Map.of("Margherita Pizza", 350.0, "Garlic Bread", 150.0));
    }

    private static Restaurant burgerKing() {
        return new Restaurant(
                "R-BURGER", "Burger King", new Location(5.0, 0.0), true,
                Map.of("Veg Burger", 240.0, "French Fries", 110.0));
    }

    private static Restaurant spiceGarden() {
        return new Restaurant(
                "R-SPICE", "Spice Garden", new Location(0.0, 5.0), true,
                Map.of("Paneer Biryani", 400.0, "Butter Naan", 60.0));
    }

    private static Restaurant sushiWorld() {
        return new Restaurant(
                "R-SUSHI", "Sushi World", new Location(5.0, 5.0), true,
                Map.of("California Roll", 380.0, "Miso Soup", 120.0));
    }

    private static Restaurant sweetTreats() {
        return new Restaurant(
                "R-SWEET", "Sweet Treats", new Location(10.0, 0.0), true,
                Map.of("Chocolate Cake", 550.0, "Ice Cream", 200.0));
    }

    private static final class DemoSystem {
        private final FakeTimeProvider timeProvider;
        private final AllocationService allocationService;
        private final DeliveryFeeCalculator feeCalculator;
        private final OrderService orderService;
        private final DelayMonitorService delayMonitorService;
        private final PartnerService partnerService;

        private DemoSystem(
                FakeTimeProvider timeProvider,
                AllocationService allocationService,
                DeliveryFeeCalculator feeCalculator,
                OrderService orderService,
                DelayMonitorService delayMonitorService,
                PartnerService partnerService) {
            this.timeProvider = timeProvider;
            this.allocationService = allocationService;
            this.feeCalculator = feeCalculator;
            this.orderService = orderService;
            this.delayMonitorService = delayMonitorService;
            this.partnerService = partnerService;
        }
    }
}
