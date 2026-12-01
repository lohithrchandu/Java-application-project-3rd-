package com.gather.backend.auth;

import com.gather.backend.auth.dto.AuthResponse;
import com.gather.backend.auth.dto.CustomerRegistrationRequest;
import com.gather.backend.auth.dto.LoginRequest;
import com.gather.backend.auth.dto.PartnerRegistrationRequest;
import com.gather.backend.auth.dto.RestaurantRegistrationRequest;
import com.gather.backend.auth.error.InvalidCredentialsException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import models.PartnerCategory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final InMemoryUserStore userStore;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokenService;

    public AuthService(
            InMemoryUserStore userStore,
            PasswordEncoder passwordEncoder,
            JwtTokenService tokenService) {
        this.userStore = userStore;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        UserAccount account = userStore.findByEmail(email)
                .filter(user -> passwordEncoder.matches(
                        request.password(), user.passwordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return responseFor(account);
    }

    public AuthResponse registerCustomer(
            CustomerRegistrationRequest request) {
        return register(request.email(), request.password(), request.name(),
                UserRole.CUSTOMER, null, null, null, Set.of());
    }

    public AuthResponse registerRestaurant(
            RestaurantRegistrationRequest request) {
        validateCoordinates(request.x(), request.y());
        return register(request.email(), request.password(), request.name(),
                UserRole.RESTAURANT, request.x(), request.y(), null, Set.of());
    }

    public AuthResponse registerPartner(PartnerRegistrationRequest request) {
        validateCoordinates(request.x(), request.y());
        return register(request.email(), request.password(), request.name(),
                UserRole.DELIVERY_PARTNER, request.x(), request.y(),
                request.category(), Set.of());
    }

    private AuthResponse register(
            String email,
            String password,
            String name,
            UserRole role,
            Double x,
            Double y,
            PartnerCategory category,
            Set<String> ownedRestaurantIds) {
        UserAccount account = new UserAccount(
                normalizeEmail(email),
                name.trim(),
                passwordEncoder.encode(password),
                role,
                x,
                y,
                category,
                ownedRestaurantIds);
        return responseFor(userStore.register(account));
    }

    private AuthResponse responseFor(UserAccount account) {
        return new AuthResponse(tokenService.issue(account), account.role());
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validateCoordinates(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException(
                    "coordinates must be finite numbers");
        }
    }
}
