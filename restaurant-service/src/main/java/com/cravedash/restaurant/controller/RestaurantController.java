package com.cravedash.restaurant.controller;

import com.cravedash.common.contract.InterServiceContracts.RestaurantFulfillmentRequest;
import com.cravedash.common.contract.InterServiceContracts.RestaurantFulfillmentResponse;
import com.cravedash.common.contract.InterServiceContracts.StockReleaseRequest;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.restaurant.dto.RestaurantDtos.*;
import com.cravedash.restaurant.service.RestaurantService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/restaurants")
public class RestaurantController {

    private final RestaurantService restaurantService;

    public RestaurantController(RestaurantService restaurantService) {
        this.restaurantService = restaurantService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<RestaurantResponse>>> listRestaurants(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String cuisine,
            @RequestParam(required = false) Boolean openOnly,
            @RequestParam(required = false) String query) {
        return ResponseEntity.ok(ApiResponse.ok("Restaurants retrieved.",
                restaurantService.searchRestaurants(city, cuisine, openOnly, query)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RestaurantResponse>> getRestaurant(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Restaurant details retrieved.",
                restaurantService.getRestaurantById(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<ApiResponse<RestaurantResponse>> createRestaurant(
            @Valid @RequestBody RestaurantRequest request,
            Authentication authentication) {
        RestaurantResponse created = restaurantService.createRestaurant(request, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Restaurant created successfully.", created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<ApiResponse<RestaurantResponse>> updateRestaurant(
            @PathVariable Long id,
            @Valid @RequestBody RestaurantRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Restaurant updated successfully.",
                restaurantService.updateRestaurant(id, request)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<ApiResponse<RestaurantResponse>> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody RestaurantStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Restaurant status updated.",
                restaurantService.updateRestaurantStatus(id, request.open())));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<Void> deleteRestaurant(@PathVariable Long id) {
        restaurantService.deleteRestaurant(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{restaurantId}/menu")
    public ResponseEntity<ApiResponse<List<MenuItemResponse>>> getMenu(
            @PathVariable Long restaurantId,
            @RequestParam(required = false) Boolean availableOnly,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean vegetarian) {
        return ResponseEntity.ok(ApiResponse.ok("Menu retrieved.",
                restaurantService.getMenu(restaurantId, availableOnly, category, vegetarian)));
    }

    @PostMapping("/{restaurantId}/menu")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<ApiResponse<MenuItemResponse>> addMenuItem(
            @PathVariable Long restaurantId,
            @Valid @RequestBody MenuItemRequest request) {
        MenuItemResponse created = restaurantService.addMenuItem(restaurantId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Menu item added successfully.", created));
    }

    @PutMapping("/{restaurantId}/menu/{itemId}")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<ApiResponse<MenuItemResponse>> updateMenuItem(
            @PathVariable Long restaurantId,
            @PathVariable Long itemId,
            @Valid @RequestBody MenuItemRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Menu item updated successfully.",
                restaurantService.updateMenuItem(restaurantId, itemId, request)));
    }

    @PatchMapping("/{restaurantId}/menu/{itemId}/availability")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<ApiResponse<MenuItemResponse>> updateItemAvailability(
            @PathVariable Long restaurantId,
            @PathVariable Long itemId,
            @Valid @RequestBody MenuAvailabilityRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Menu item availability updated in real time.",
                restaurantService.updateMenuItemAvailability(restaurantId, itemId, request)));
    }

    @DeleteMapping("/{restaurantId}/menu/{itemId}")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'ADMIN')")
    public ResponseEntity<Void> deleteMenuItem(@PathVariable Long restaurantId, @PathVariable Long itemId) {
        restaurantService.deleteMenuItem(restaurantId, itemId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Inter-service endpoint invoked by Order Service to validate menu availability,
     * reserve stock, and trigger Payment Service settlement (Order -> Restaurant -> Payment).
     */
    @PostMapping("/{restaurantId}/fulfill-order")
    public ResponseEntity<ApiResponse<RestaurantFulfillmentResponse>> fulfillOrder(
            @PathVariable Long restaurantId,
            @Valid @RequestBody RestaurantFulfillmentRequest request) {
        RestaurantFulfillmentResponse result =
                restaurantService.fulfillOrderAndSettlePayment(restaurantId, request);
        return ResponseEntity.ok(ApiResponse.ok("Order validated and payment processed via Restaurant Service.", result));
    }

    @PostMapping("/{restaurantId}/menu/release-stock")
    public ResponseEntity<ApiResponse<Void>> releaseStock(
            @PathVariable Long restaurantId,
            @Valid @RequestBody StockReleaseRequest request) {
        restaurantService.releaseStock(restaurantId, request);
        return ResponseEntity.ok(ApiResponse.ok("Reserved menu stock released.", null));
    }
}
