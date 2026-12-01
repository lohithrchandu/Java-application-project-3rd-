package com.gather.backend.api;

import com.gather.backend.api.dto.CartItemRequest;
import com.gather.backend.api.dto.CartResponse;
import com.gather.backend.api.dto.CheckoutResponse;
import com.gather.backend.api.dto.DeliveryAddressRequest;
import com.gather.backend.api.dto.DeliveryAddressResponse;
import com.gather.backend.api.dto.OrderResponse;
import com.gather.backend.api.dto.PaymentResponse;
import com.gather.backend.api.dto.PaymentSimulationRequest;
import com.gather.backend.api.dto.TrackingResponse;
import com.gather.backend.service.DeliveryPlatformService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class CustomerController {
    private final DeliveryPlatformService platform;

    public CustomerController(DeliveryPlatformService platform) {
        this.platform = platform;
    }

    @GetMapping("/cart")
    public CartResponse getCart(@AuthenticationPrincipal Jwt jwt) {
        return platform.cart(jwt.getSubject());
    }

    @PostMapping("/cart/items")
    public CartResponse addCartItem(
            @Valid @RequestBody CartItemRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.addCartItem(
                jwt.getSubject(), request.menuItemId(), request.quantity());
    }

    @DeleteMapping("/cart/items/{menuItemId}")
    public CartResponse removeCartItem(
            @PathVariable String menuItemId,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.removeCartItem(jwt.getSubject(), menuItemId);
    }

    @GetMapping("/customers/me/delivery-address")
    public DeliveryAddressResponse getAddress(
            @AuthenticationPrincipal Jwt jwt) {
        return platform.address(jwt.getSubject());
    }

    @PutMapping("/customers/me/delivery-address")
    public DeliveryAddressResponse saveAddress(
            @Valid @RequestBody DeliveryAddressRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.saveAddress(jwt.getSubject(), request);
    }

    @PostMapping("/checkout")
    public CheckoutResponse checkout(@AuthenticationPrincipal Jwt jwt) {
        return platform.checkout(jwt.getSubject());
    }

    @PostMapping("/payments/simulate")
    public PaymentResponse simulatePayment(
            @Valid @RequestBody PaymentSimulationRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.simulatePayment(
                jwt.getSubject(),
                request.providerOrderId(),
                request.outcome());
    }

    @GetMapping("/orders")
    public List<OrderResponse> orders(@AuthenticationPrincipal Jwt jwt) {
        return platform.customerOrders(jwt.getSubject());
    }

    @PostMapping("/orders/{orderId}/cancel")
    public ResponseEntity<Void> cancelOrder(
            @PathVariable String orderId,
            @AuthenticationPrincipal Jwt jwt) {
        platform.cancelOrder(jwt.getSubject(), orderId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/orders/{orderId}/tracking")
    public TrackingResponse tracking(
            @PathVariable String orderId,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.tracking(
                jwt.getSubject(),
                com.gather.backend.auth.UserRole.valueOf(
                        jwt.getClaimAsString("role")),
                orderId);
    }

    @GetMapping("/orders/{orderId}/payment")
    public PaymentResponse payment(
            @PathVariable String orderId,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.paymentForOrder(jwt.getSubject(), orderId);
    }
}
