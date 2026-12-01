package com.gather.backend.api;

import com.gather.backend.api.dto.MenuItemRequest;
import com.gather.backend.api.dto.MenuItemResponse;
import com.gather.backend.api.dto.OrderResponse;
import com.gather.backend.api.dto.RestaurantRequest;
import com.gather.backend.api.dto.RestaurantResponse;
import com.gather.backend.auth.UserRole;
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
@RequestMapping("/api/restaurants")
public class RestaurantController {
    private final DeliveryPlatformService platform;

    public RestaurantController(DeliveryPlatformService platform) {
        this.platform = platform;
    }

    @GetMapping
    public List<RestaurantResponse> getRestaurants() {
        return platform.restaurants();
    }

    @GetMapping("/mine")
    public List<RestaurantResponse> getMyRestaurants(
            @AuthenticationPrincipal Jwt jwt) {
        return platform.restaurantsForOwner(jwt.getSubject());
    }

    @GetMapping("/mine/orders")
    public List<OrderResponse> getMyRestaurantOrders(
            @AuthenticationPrincipal Jwt jwt) {
        return platform.restaurantOrders(jwt.getSubject());
    }

    @PostMapping
    public ResponseEntity<RestaurantResponse> createRestaurant(
            @Valid @RequestBody RestaurantRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(platform.createRestaurant(jwt.getSubject(), request));
    }

    @GetMapping("/{restaurantId}/menu")
    public List<MenuItemResponse> getMenu(
            @PathVariable String restaurantId,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.menu(
                restaurantId, jwt.getSubject(),
                UserRole.valueOf(jwt.getClaimAsString("role")));
    }

    @PutMapping("/{restaurantId}")
    public RestaurantResponse updateRestaurant(
            @PathVariable String restaurantId,
            @Valid @RequestBody RestaurantRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.updateRestaurant(
                jwt.getSubject(), restaurantId, request);
    }

    @DeleteMapping("/{restaurantId}")
    public ResponseEntity<Void> deleteRestaurant(
            @PathVariable String restaurantId,
            @AuthenticationPrincipal Jwt jwt) {
        platform.deleteRestaurant(jwt.getSubject(), restaurantId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{restaurantId}/menu")
    public ResponseEntity<MenuItemResponse> addMenuItem(
            @PathVariable String restaurantId,
            @Valid @RequestBody MenuItemRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(platform.addMenuItem(
                        jwt.getSubject(), restaurantId, request));
    }

    @PutMapping("/{restaurantId}/menu/{menuItemId}")
    public MenuItemResponse updateMenuItem(
            @PathVariable String restaurantId,
            @PathVariable String menuItemId,
            @Valid @RequestBody MenuItemRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return platform.updateMenuItem(
                jwt.getSubject(), restaurantId, menuItemId, request);
    }

    @DeleteMapping("/{restaurantId}/menu/{menuItemId}")
    public ResponseEntity<Void> deleteMenuItem(
            @PathVariable String restaurantId,
            @PathVariable String menuItemId,
            @AuthenticationPrincipal Jwt jwt) {
        platform.deleteMenuItem(
                jwt.getSubject(), restaurantId, menuItemId);
        return ResponseEntity.noContent().build();
    }
}
