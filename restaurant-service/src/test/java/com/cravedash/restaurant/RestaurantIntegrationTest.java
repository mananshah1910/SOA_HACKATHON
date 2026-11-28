package com.cravedash.restaurant;

import com.cravedash.common.contract.InterServiceContracts.*;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.common.security.JwtTokenProvider;
import com.cravedash.restaurant.client.PaymentServiceClient;
import com.cravedash.restaurant.dto.RestaurantDtos.MenuAvailabilityRequest;
import com.cravedash.restaurant.dto.RestaurantDtos.MenuItemRequest;
import com.cravedash.restaurant.dto.RestaurantDtos.RestaurantRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:restaurant_integration_test;DB_CLOSE_DELAY=-1"
})
class RestaurantIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private PaymentServiceClient paymentServiceClient;

    @Test
    void shouldManageMenuRealtimeAvailabilityAndFulfillOrderToPayment() throws Exception {
        String ownerToken = jwtTokenProvider.generateAccessToken(2L, "owner1", "owner1@cravedash.com", "RESTAURANT_OWNER");
        String customerToken = jwtTokenProvider.generateAccessToken(3L, "customer1", "customer1@cravedash.com", "CUSTOMER");

        // Public GET restaurants works without auth
        mockMvc.perform(get("/api/restaurants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        // Customer cannot create restaurant -> 403 Forbidden
        RestaurantRequest newRest = new RestaurantRequest(
                "Coastal Curry House", "Seafood", "Fresh coastal dishes",
                "10 Beach Rd", "Goa", "+91-832-222333", 25, true);
        mockMvc.perform(post("/api/restaurants")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newRest)))
                .andExpect(status().isForbidden());

        // Owner creates restaurant -> 201 Created
        MvcResult restResult = mockMvc.perform(post("/api/restaurants")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newRest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Coastal Curry House"))
                .andReturn();
        Long restaurantId = objectMapper.readTree(restResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Owner adds menu item -> 201 Created
        MenuItemRequest itemReq = new MenuItemRequest(
                "Goan Fish Curry", "Tangy coconut curry", "Main Course",
                new BigDecimal("420.00"), true, 10, false, 15);
        MvcResult itemResult = mockMvc.perform(post("/api/restaurants/" + restaurantId + "/menu")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(itemReq)))
                .andExpect(status().isCreated())
                .andReturn();
        Long itemId = objectMapper.readTree(itemResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Real-time availability toggle
        mockMvc.perform(patch("/api/restaurants/" + restaurantId + "/menu/" + itemId + "/availability")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MenuAvailabilityRequest(true, 12))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stockQuantity").value(12));

        // Inter-service Restaurant -> Payment fulfillment
        when(paymentServiceClient.processPayment(any(PaymentProcessRequest.class)))
                .thenReturn(ApiResponse.ok("Paid", new PaymentProcessResponse(
                        101L, "TXN-MOCK-101", "ORD-TEST-1", new BigDecimal("840.00"), "UPI", "SUCCESS", null)));

        RestaurantFulfillmentRequest fulfillReq = new RestaurantFulfillmentRequest(
                "ORD-TEST-1", 3L, "UPI", "PAY-ORD-TEST-1", false, List.of(new OrderItemRequest(itemId, 2)));

        mockMvc.perform(post("/api/restaurants/" + restaurantId + "/fulfill-order")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fulfillReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(840.00))
                .andExpect(jsonPath("$.data.payment.status").value("SUCCESS"));

        // Verify stock decremented from 12 to 10
        mockMvc.perform(get("/api/restaurants/" + restaurantId + "/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].stockQuantity").value(10));
    }
}
