package com.cravedash.restaurant.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class RestaurantDtos {

    private RestaurantDtos() {
    }

    public record RestaurantRequest(
            @NotBlank(message = "Restaurant name is required")
            String name,

            @NotBlank(message = "Cuisine type is required")
            String cuisineType,

            String description,

            @NotBlank(message = "Address is required")
            String address,

            @NotBlank(message = "City is required")
            String city,

            String phone,

            @Min(value = 5, message = "Delivery time must be at least 5 minutes")
            @Max(value = 180, message = "Delivery time cannot exceed 180 minutes")
            Integer deliveryTimeMinutes,

            Boolean open
    ) {
    }

    public record RestaurantStatusRequest(
            @NotNull(message = "open status is required")
            Boolean open
    ) {
    }

    public record MenuItemRequest(
            @NotBlank(message = "Menu item name is required")
            String name,

            String description,

            @NotBlank(message = "Category is required")
            String category,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be positive")
            BigDecimal price,

            Boolean available,

            @NotNull(message = "Stock quantity is required")
            @Min(value = 0, message = "Stock quantity cannot be negative")
            Integer stockQuantity,

            Boolean vegetarian,

            @Min(value = 1, message = "Preparation time must be at least 1 minute")
            Integer preparationTimeMinutes
    ) {
    }

    public record MenuAvailabilityRequest(
            @NotNull(message = "available flag is required")
            Boolean available,

            @Min(value = 0, message = "stockQuantity cannot be negative")
            Integer stockQuantity
    ) {
    }

    public record MenuItemResponse(
            Long id,
            Long restaurantId,
            String name,
            String description,
            String category,
            BigDecimal price,
            boolean available,
            Integer stockQuantity,
            boolean vegetarian,
            Integer preparationTimeMinutes,
            Instant updatedAt
    ) {
    }

    public record RestaurantResponse(
            Long id,
            String name,
            String cuisineType,
            String description,
            String address,
            String city,
            String phone,
            String ownerUsername,
            Double rating,
            boolean open,
            Integer deliveryTimeMinutes,
            List<MenuItemResponse> menuItems,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}
