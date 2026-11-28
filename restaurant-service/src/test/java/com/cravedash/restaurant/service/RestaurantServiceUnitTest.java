package com.cravedash.restaurant.service;

import com.cravedash.common.contract.InterServiceContracts.*;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.common.exception.BusinessValidationException;
import com.cravedash.restaurant.client.PaymentServiceClient;
import com.cravedash.restaurant.entity.MenuItem;
import com.cravedash.restaurant.entity.Restaurant;
import com.cravedash.restaurant.repository.MenuItemRepository;
import com.cravedash.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RestaurantServiceUnitTest {

    @Mock
    private RestaurantRepository restaurantRepository;

    @Mock
    private MenuItemRepository menuItemRepository;

    @Mock
    private PaymentServiceClient paymentServiceClient;

    private RestaurantService restaurantService;

    @BeforeEach
    void setUp() {
        restaurantService = new RestaurantService(restaurantRepository, menuItemRepository, paymentServiceClient);
    }

    @Test
    void shouldRestoreReservedStockWhenPaymentFails() {
        Restaurant restaurant = new Restaurant();
        restaurant.setId(1L);
        restaurant.setName("Spice Route");
        restaurant.setOpen(true);
        restaurant.setDeliveryTimeMinutes(25);

        MenuItem item = new MenuItem();
        item.setId(10L);
        item.setRestaurant(restaurant);
        item.setName("Paneer Tikka");
        item.setPrice(new BigDecimal("300.00"));
        item.setStockQuantity(5);
        item.setAvailable(true);

        when(restaurantRepository.findById(1L)).thenReturn(Optional.of(restaurant));
        when(menuItemRepository.findByIdAndRestaurantId(10L, 1L)).thenReturn(Optional.of(item));
        when(menuItemRepository.save(any(MenuItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentServiceClient.processPayment(any(PaymentProcessRequest.class)))
                .thenReturn(new ApiResponse<>(false, "Declined",
                        new PaymentProcessResponse(50L, "TXN-FAIL", "ORD-1", new BigDecimal("600.00"),
                                "UPI", "FAILED", "Insufficient funds"), null, null));

        var resp = restaurantService.fulfillOrderAndSettlePayment(1L, new RestaurantFulfillmentRequest(
                "ORD-1", 3L, "UPI", "KEY-1", true, List.of(new OrderItemRequest(10L, 2))));

        assertEquals("FAILED", resp.payment().status());
        assertEquals(5, item.getStockQuantity(), "Stock must be restored when payment fails");
        assertTrue(item.isAvailable());
    }

    @Test
    void shouldRejectOrderForClosedRestaurant() {
        Restaurant closed = new Restaurant();
        closed.setId(2L);
        closed.setName("Closed Diner");
        closed.setOpen(false);
        when(restaurantRepository.findById(2L)).thenReturn(Optional.of(closed));

        assertThrows(BusinessValidationException.class, () ->
                restaurantService.fulfillOrderAndSettlePayment(2L, new RestaurantFulfillmentRequest(
                        "ORD-2", 3L, "UPI", "KEY-2", false, List.of(new OrderItemRequest(1L, 1)))));
    }
}
