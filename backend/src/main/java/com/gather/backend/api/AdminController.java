package com.gather.backend.api;

import com.gather.backend.api.dto.AdminOverviewResponse;
import com.gather.backend.api.dto.AdminPaymentResponse;
import com.gather.backend.api.dto.CustomerSummaryResponse;
import com.gather.backend.api.dto.OrderResponse;
import com.gather.backend.api.dto.PartnerResponse;
import com.gather.backend.api.dto.RestaurantResponse;
import com.gather.backend.api.dto.StrategyRequest;
import com.gather.backend.service.DeliveryPlatformService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final DeliveryPlatformService platform;

    public AdminController(DeliveryPlatformService platform) {
        this.platform = platform;
    }

    @GetMapping("/overview")
    public AdminOverviewResponse overview() {
        return platform.adminOverview();
    }

    @GetMapping("/settings")
    public Map<String, String> settings() {
        return platform.adminSettings();
    }

    @GetMapping("/customers")
    public List<CustomerSummaryResponse> customers() {
        return platform.adminCustomers();
    }

    @GetMapping("/restaurants")
    public List<RestaurantResponse> restaurants() {
        return platform.adminRestaurants();
    }

    @GetMapping("/partners")
    public List<PartnerResponse> partners() {
        return platform.partners();
    }

    @PatchMapping("/partners/{partnerId}/status")
    public PartnerResponse updatePartnerStatus(
            @PathVariable String partnerId,
            @Valid @RequestBody com.gather.backend.api.dto.PartnerStatusRequest request) {
        return platform.updatePartnerStatusByAdmin(
                partnerId, request.status());
    }

    @GetMapping("/orders")
    public List<OrderResponse> orders() {
        return platform.adminOrders();
    }

    @GetMapping("/payments")
    public List<AdminPaymentResponse> payments() {
        return platform.adminPayments();
    }

    @PutMapping("/allocation-strategy")
    public Map<String, String> setAllocationStrategy(
            @Valid @RequestBody StrategyRequest request) {
        platform.updateAllocationStrategy(request.strategy());
        return Map.of("strategy", request.strategy().toUpperCase());
    }

    @PutMapping("/delivery-fee-strategy")
    public Map<String, String> setDeliveryFeeStrategy(
            @Valid @RequestBody StrategyRequest request) {
        platform.updateFeeStrategy(request.strategy());
        return Map.of("strategy", request.strategy().toUpperCase());
    }
}
