package com.cravedash.restaurant.service;

import com.cravedash.common.contract.InterServiceContracts.*;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.common.exception.BusinessValidationException;
import com.cravedash.common.exception.ResourceNotFoundException;
import com.cravedash.common.exception.ServiceIntegrationException;
import com.cravedash.restaurant.client.PaymentServiceClient;
import com.cravedash.restaurant.dto.RestaurantDtos.*;
import com.cravedash.restaurant.entity.MenuItem;
import com.cravedash.restaurant.entity.Restaurant;
import com.cravedash.restaurant.repository.MenuItemRepository;
import com.cravedash.restaurant.repository.RestaurantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RestaurantService {

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final PaymentServiceClient paymentServiceClient;

    public RestaurantService(RestaurantRepository restaurantRepository,
                             MenuItemRepository menuItemRepository,
                             PaymentServiceClient paymentServiceClient) {
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.paymentServiceClient = paymentServiceClient;
    }

    @Transactional(readOnly = true)
    public List<RestaurantResponse> searchRestaurants(String city, String cuisine, Boolean openOnly, String query) {
        return restaurantRepository.searchRestaurants(
                        blankToNull(city), blankToNull(cuisine), openOnly, blankToNull(query))
                .stream()
                .map(r -> toRestaurantResponse(r, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public RestaurantResponse getRestaurantById(Long id) {
        Restaurant restaurant = findRestaurantOrThrow(id);
        return toRestaurantResponse(restaurant, true);
    }

    @Transactional
    public RestaurantResponse createRestaurant(RestaurantRequest request, String ownerUsername) {
        Restaurant restaurant = new Restaurant();
        restaurant.setName(request.name().trim());
        restaurant.setCuisineType(request.cuisineType().trim());
        restaurant.setDescription(request.description());
        restaurant.setAddress(request.address().trim());
        restaurant.setCity(request.city().trim());
        restaurant.setPhone(request.phone());
        restaurant.setOwnerUsername(ownerUsername);
        restaurant.setDeliveryTimeMinutes(request.deliveryTimeMinutes() != null ? request.deliveryTimeMinutes() : 30);
        restaurant.setOpen(request.open() == null || request.open());
        restaurant.setRating(4.5);

        return toRestaurantResponse(restaurantRepository.save(restaurant), true);
    }

    @Transactional
    public RestaurantResponse updateRestaurant(Long id, RestaurantRequest request) {
        Restaurant restaurant = findRestaurantOrThrow(id);
        restaurant.setName(request.name().trim());
        restaurant.setCuisineType(request.cuisineType().trim());
        restaurant.setDescription(request.description());
        restaurant.setAddress(request.address().trim());
        restaurant.setCity(request.city().trim());
        restaurant.setPhone(request.phone());
        if (request.deliveryTimeMinutes() != null) {
            restaurant.setDeliveryTimeMinutes(request.deliveryTimeMinutes());
        }
        if (request.open() != null) {
            restaurant.setOpen(request.open());
        }
        return toRestaurantResponse(restaurantRepository.save(restaurant), true);
    }

    @Transactional
    public RestaurantResponse updateRestaurantStatus(Long id, boolean open) {
        Restaurant restaurant = findRestaurantOrThrow(id);
        restaurant.setOpen(open);
        return toRestaurantResponse(restaurantRepository.save(restaurant), false);
    }

    @Transactional
    public void deleteRestaurant(Long id) {
        Restaurant restaurant = findRestaurantOrThrow(id);
        restaurantRepository.delete(restaurant);
    }

    @Transactional(readOnly = true)
    public List<MenuItemResponse> getMenu(Long restaurantId, Boolean availableOnly, String category, Boolean vegetarian) {
        findRestaurantOrThrow(restaurantId);
        List<MenuItem> items = Boolean.TRUE.equals(availableOnly)
                ? menuItemRepository.findByRestaurantIdAndAvailableTrue(restaurantId)
                : menuItemRepository.findByRestaurantId(restaurantId);

        return items.stream()
                .filter(i -> category == null || category.isBlank() || i.getCategory().equalsIgnoreCase(category))
                .filter(i -> vegetarian == null || i.isVegetarian() == vegetarian)
                .map(this::toMenuItemResponse)
                .toList();
    }

    @Transactional
    public MenuItemResponse addMenuItem(Long restaurantId, MenuItemRequest request) {
        Restaurant restaurant = findRestaurantOrThrow(restaurantId);
        MenuItem item = new MenuItem();
        item.setRestaurant(restaurant);
        item.setName(request.name().trim());
        item.setDescription(request.description());
        item.setCategory(request.category().trim());
        item.setPrice(request.price());
        item.setStockQuantity(request.stockQuantity());
        item.setAvailable(request.available() != null ? request.available() : request.stockQuantity() > 0);
        item.setVegetarian(request.vegetarian() != null && request.vegetarian());
        item.setPreparationTimeMinutes(request.preparationTimeMinutes() != null ? request.preparationTimeMinutes() : 15);
        return toMenuItemResponse(menuItemRepository.save(item));
    }

    @Transactional
    public MenuItemResponse updateMenuItem(Long restaurantId, Long itemId, MenuItemRequest request) {
        MenuItem item = menuItemRepository.findByIdAndRestaurantId(itemId, restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Menu item " + itemId + " not found for restaurant " + restaurantId));
        item.setName(request.name().trim());
        item.setDescription(request.description());
        item.setCategory(request.category().trim());
        item.setPrice(request.price());
        item.setStockQuantity(request.stockQuantity());
        if (request.available() != null) {
            item.setAvailable(request.available());
        }
        if (request.vegetarian() != null) {
            item.setVegetarian(request.vegetarian());
        }
        if (request.preparationTimeMinutes() != null) {
            item.setPreparationTimeMinutes(request.preparationTimeMinutes());
        }
        return toMenuItemResponse(menuItemRepository.save(item));
    }

    @Transactional
    public MenuItemResponse updateMenuItemAvailability(Long restaurantId, Long itemId, MenuAvailabilityRequest request) {
        MenuItem item = menuItemRepository.findByIdAndRestaurantId(itemId, restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Menu item " + itemId + " not found for restaurant " + restaurantId));
        item.setAvailable(request.available());
        if (request.stockQuantity() != null) {
            item.setStockQuantity(request.stockQuantity());
            if (request.stockQuantity() == 0) {
                item.setAvailable(false);
            }
        }
        return toMenuItemResponse(menuItemRepository.save(item));
    }

    @Transactional
    public void deleteMenuItem(Long restaurantId, Long itemId) {
        MenuItem item = menuItemRepository.findByIdAndRestaurantId(itemId, restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Menu item " + itemId + " not found for restaurant " + restaurantId));
        menuItemRepository.delete(item);
    }

    /**
     * Core inter-service orchestration hop: Order Service -> Restaurant Service -> Payment Service.
     * Validates restaurant open status, item availability and stock, reserves inventory,
     * invokes Payment Service via Eureka-backed Feign client, and releases stock if payment fails.
     */
    @Transactional
    public RestaurantFulfillmentResponse fulfillOrderAndSettlePayment(Long restaurantId,
                                                                      RestaurantFulfillmentRequest request) {
        Restaurant restaurant = findRestaurantOrThrow(restaurantId);
        if (!restaurant.isOpen()) {
            throw new BusinessValidationException("Restaurant '" + restaurant.getName() + "' is currently closed.");
        }

        Map<Long, Integer> reservedQuantities = new HashMap<>();
        List<ValidatedOrderItem> validatedItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (OrderItemRequest reqItem : request.items()) {
            MenuItem menuItem = menuItemRepository.findByIdAndRestaurantId(reqItem.menuItemId(), restaurantId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Menu item " + reqItem.menuItemId() + " does not belong to restaurant " + restaurantId));

            if (!menuItem.isAvailable()) {
                throw new BusinessValidationException("Menu item '" + menuItem.getName() + "' is currently unavailable.");
            }
            if (menuItem.getStockQuantity() < reqItem.quantity()) {
                throw new BusinessValidationException(
                        "Insufficient stock for '" + menuItem.getName() + "'. Requested: "
                                + reqItem.quantity() + ", available: " + menuItem.getStockQuantity());
            }

            int updatedStock = menuItem.getStockQuantity() - reqItem.quantity();
            menuItem.setStockQuantity(updatedStock);
            if (updatedStock == 0) {
                menuItem.setAvailable(false);
            }
            menuItemRepository.save(menuItem);
            reservedQuantities.merge(menuItem.getId(), reqItem.quantity(), Integer::sum);

            BigDecimal lineTotal = menuItem.getPrice().multiply(BigDecimal.valueOf(reqItem.quantity()));
            totalAmount = totalAmount.add(lineTotal);

            validatedItems.add(new ValidatedOrderItem(
                    menuItem.getId(),
                    menuItem.getName(),
                    menuItem.getPrice(),
                    reqItem.quantity(),
                    lineTotal
            ));
        }

        // Downstream call: Restaurant Service -> Payment Service
        PaymentProcessRequest paymentRequest = new PaymentProcessRequest(
                request.orderNumber(),
                request.customerId(),
                restaurantId,
                totalAmount,
                request.paymentMethod(),
                request.idempotencyKey(),
                request.simulatePaymentFailure()
        );

        PaymentProcessResponse paymentResult;
        try {
            ApiResponse<PaymentProcessResponse> paymentApiResp = paymentServiceClient.processPayment(paymentRequest);
            if (paymentApiResp == null || paymentApiResp.getData() == null) {
                restoreReservedStock(restaurantId, reservedQuantities);
                throw new ServiceIntegrationException("Empty response received from Payment Service.");
            }
            paymentResult = paymentApiResp.getData();
        } catch (ServiceIntegrationException ex) {
            throw ex;
        } catch (Exception ex) {
            restoreReservedStock(restaurantId, reservedQuantities);
            throw new ServiceIntegrationException("Payment Service call failed: " + ex.getMessage(), ex);
        }

        if (!"SUCCESS".equalsIgnoreCase(paymentResult.status())) {
            restoreReservedStock(restaurantId, reservedQuantities);
        }

        return new RestaurantFulfillmentResponse(
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getDeliveryTimeMinutes(),
                totalAmount,
                validatedItems,
                paymentResult
        );
    }

    @Transactional
    public void releaseStock(Long restaurantId, StockReleaseRequest request) {
        findRestaurantOrThrow(restaurantId);
        Map<Long, Integer> releaseMap = new HashMap<>();
        for (OrderItemRequest item : request.items()) {
            releaseMap.merge(item.menuItemId(), item.quantity(), Integer::sum);
        }
        restoreReservedStock(restaurantId, releaseMap);
    }

    private void restoreReservedStock(Long restaurantId, Map<Long, Integer> quantities) {
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            menuItemRepository.findByIdAndRestaurantId(entry.getKey(), restaurantId).ifPresent(item -> {
                item.setStockQuantity(item.getStockQuantity() + entry.getValue());
                if (item.getStockQuantity() > 0) {
                    item.setAvailable(true);
                }
                menuItemRepository.save(item);
            });
        }
    }

    private Restaurant findRestaurantOrThrow(Long id) {
        return restaurantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found with id: " + id));
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private RestaurantResponse toRestaurantResponse(Restaurant r, boolean includeMenu) {
        List<MenuItemResponse> menu = includeMenu
                ? menuItemRepository.findByRestaurantId(r.getId()).stream().map(this::toMenuItemResponse).toList()
                : null;
        return new RestaurantResponse(
                r.getId(),
                r.getName(),
                r.getCuisineType(),
                r.getDescription(),
                r.getAddress(),
                r.getCity(),
                r.getPhone(),
                r.getOwnerUsername(),
                r.getRating(),
                r.isOpen(),
                r.getDeliveryTimeMinutes(),
                menu,
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private MenuItemResponse toMenuItemResponse(MenuItem item) {
        return new MenuItemResponse(
                item.getId(),
                item.getRestaurant().getId(),
                item.getName(),
                item.getDescription(),
                item.getCategory(),
                item.getPrice(),
                item.isAvailable(),
                item.getStockQuantity(),
                item.isVegetarian(),
                item.getPreparationTimeMinutes(),
                item.getUpdatedAt()
        );
    }
}
