package com.gather.backend.auth;

import java.util.Set;
import models.PartnerCategory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class DemoAccountSeeder implements ApplicationRunner {
    private final InMemoryUserStore userStore;
    private final PasswordEncoder passwordEncoder;
    private final String demoPassword;

    public DemoAccountSeeder(
            InMemoryUserStore userStore,
            PasswordEncoder passwordEncoder,
            @Value("${app.demo.password}") String demoPassword) {
        this.userStore = userStore;
        this.passwordEncoder = passwordEncoder;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("customer@gather.test", "Demo Customer",
                UserRole.CUSTOMER, null, null, null, Set.of());
        seed("restaurant@gather.test", "Demo Restaurant",
                UserRole.RESTAURANT, 5.0, 0.0, null,
                Set.of("R-BURGER"));
        seed("partner@gather.test", "Demo Delivery Partner",
                UserRole.DELIVERY_PARTNER, 5.0, 0.0,
                PartnerCategory.BIKE, Set.of());
        seed("admin@gather.test", "Demo Admin",
                UserRole.ADMIN, null, null, null, Set.of());
    }

    private void seed(
            String email,
            String name,
            UserRole role,
            Double x,
            Double y,
            PartnerCategory category,
            Set<String> ownedRestaurantIds) {
        userStore.seed(new UserAccount(
                email,
                name,
                passwordEncoder.encode(demoPassword),
                role,
                x,
                y,
                category,
                ownedRestaurantIds));
    }
}
