package com.gather.backend.api;

import com.gather.backend.api.dto.LocationPointResponse;
import com.gather.backend.api.dto.LocationRequest;
import com.gather.backend.api.dto.OrderResponse;
import com.gather.backend.api.dto.OrderTransitionRequest;
import com.gather.backend.api.dto.PartnerResponse;
import com.gather.backend.api.dto.PartnerStatusRequest;
import com.gather.backend.service.DeliveryPlatformService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/partners")
public class PartnerController {
    private final DeliveryPlatformService platform;

    public PartnerController(DeliveryPlatformService platform) {
        this.platform = platform;
    }

    @GetMapping
    public List<PartnerResponse> partners() {
        return platform.partners();
    }

    @GetMapping("/me")
    public PartnerResponse myProfile(@AuthenticationPrincipal Jwt jwt) {
        return platform.partner(jwt.getSubject());
    }

    @GetMapping("/me/orders")
    public List<OrderResponse> myOrders(@AuthenticationPrincipal Jwt jwt) {
        return platform.partnerOrders(jwt.getSubject());
    }

    @PatchMapping("/me/status")
    public PartnerResponse setMyStatus(
            @Valid @RequestBody PartnerStatusRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.updatePartnerStatus(jwt.getSubject(), request.status());
    }

    @PatchMapping("/me/orders/{orderId}/status")
    public List<OrderResponse> updateOrderStatus(
            @PathVariable String orderId,
            @Valid @RequestBody OrderTransitionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.partnerOrderTransition(
                jwt.getSubject(), orderId, request.status());
    }

    @PostMapping("/me/orders/{orderId}/location")
    public ResponseEntity<LocationPointResponse> shareLocation(
            @PathVariable String orderId,
            @Valid @RequestBody LocationRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(platform.shareLocation(
                        jwt.getSubject(), orderId,
                        request.latitude(), request.longitude()));
    }
}
