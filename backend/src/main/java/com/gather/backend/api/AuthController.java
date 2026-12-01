package com.gather.backend.api;

import com.gather.backend.auth.AuthService;
import com.gather.backend.auth.dto.AuthResponse;
import com.gather.backend.auth.dto.CustomerRegistrationRequest;
import com.gather.backend.auth.dto.LoginRequest;
import com.gather.backend.auth.dto.PartnerRegistrationRequest;
import com.gather.backend.auth.dto.RestaurantRegistrationRequest;
import com.gather.backend.service.DeliveryPlatformService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final DeliveryPlatformService platform;

    public AuthController(
            AuthService authService,
            DeliveryPlatformService platform) {
        this.authService = authService;
        this.platform = platform;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/register")
    public AuthResponse registerCustomer(
            @Valid @RequestBody CustomerRegistrationRequest request) {
        AuthResponse response = authService.registerCustomer(request);
        platform.persistAccountChanges();
        return response;
    }

    @PostMapping("/register/restaurant")
    public AuthResponse registerRestaurant(
            @Valid @RequestBody RestaurantRegistrationRequest request) {
        AuthResponse response = authService.registerRestaurant(request);
        platform.persistAccountChanges();
        return response;
    }

    @PostMapping("/register/partner")
    public AuthResponse registerPartner(
            @Valid @RequestBody PartnerRegistrationRequest request) {
        AuthResponse response = authService.registerPartner(request);
        platform.registerPartnerAccount(
                request.email().trim().toLowerCase(java.util.Locale.ROOT));
        return response;
    }
}
