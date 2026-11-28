package com.cravedash.restaurant.contract;

import com.cravedash.common.contract.InterServiceContracts.PaymentProcessRequest;
import com.cravedash.common.contract.InterServiceContracts.PaymentProcessResponse;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.common.security.JwtTokenProvider;
import com.cravedash.restaurant.client.PaymentServiceClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:restaurant_contract_test;DB_CLOSE_DELAY=-1"
})
@DisplayName("Producer Contract Test: RESTAURANT-SERVICE -> ORDER-SERVICE")
class RestaurantProducerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private PaymentServiceClient paymentServiceClient;

    @Test
    void shouldFulfillOrderAndReleaseStockContract() throws Exception {
        JsonNode contract = objectMapper.readTree(
                new ClassPathResource("contracts/restaurant-fulfill-order-contract.json").getInputStream());
        String jwt = jwtTokenProvider.generateAccessToken(3L, "customer1", "customer1@cravedash.com", "CUSTOMER");

        when(paymentServiceClient.processPayment(any(PaymentProcessRequest.class)))
                .thenReturn(ApiResponse.ok("Payment processed successfully.",
                        new PaymentProcessResponse(501L, "TXN-CONTRACT-501", "ORD-CONTRACT-900",
                                new BigDecimal("640.00"), "UPI", "SUCCESS", null)));

        // 1. Verify POST /api/restaurants/1/fulfill-order producer contract
        JsonNode fulfillSpec = contract.path("fulfillOrder");
        mockMvc.perform(post(fulfillSpec.path("path").asText())
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fulfillSpec.path("request"))))
                .andExpect(status().is(fulfillSpec.path("expectedStatus").asInt()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.restaurantId").value(1))
                .andExpect(jsonPath("$.data.restaurantName", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.estimatedDeliveryMinutes", greaterThan(0)))
                .andExpect(jsonPath("$.data.totalAmount").value(640.00))
                .andExpect(jsonPath("$.data.validatedItems", hasSize(1)))
                .andExpect(jsonPath("$.data.validatedItems[0].menuItemId").value(1))
                .andExpect(jsonPath("$.data.validatedItems[0].quantity").value(2))
                .andExpect(jsonPath("$.data.payment.paymentId").value(501))
                .andExpect(jsonPath("$.data.payment.transactionReference", matchesPattern("^TXN-[A-Z0-9-]+$")))
                .andExpect(jsonPath("$.data.payment.status").value("SUCCESS"));

        // 2. Verify POST /api/restaurants/1/menu/release-stock producer contract
        JsonNode releaseSpec = contract.path("releaseStock");
        mockMvc.perform(post(releaseSpec.path("path").asText())
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(releaseSpec.path("request"))))
                .andExpect(status().is(releaseSpec.path("expectedStatus").asInt()))
                .andExpect(jsonPath("$.success").value(true));
    }
}
