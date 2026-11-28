package com.cravedash.order;

import com.cravedash.common.contract.InterServiceContracts.*;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.common.security.JwtTokenProvider;
import com.cravedash.order.client.PaymentServiceClient;
import com.cravedash.order.client.RestaurantServiceClient;
import com.cravedash.order.dto.OrderDtos.*;
import com.cravedash.order.entity.OrderStatus;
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
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:order_integration_test;DB_CLOSE_DELAY=-1"
})
class OrderIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private RestaurantServiceClient restaurantServiceClient;

    @MockitoBean
    private PaymentServiceClient paymentServiceClient;

    @Test
    void shouldPlaceTrackAdvanceAndDeliverMultiItemOrder() throws Exception {
        String customerToken = jwtTokenProvider.generateAccessToken(3L, "customer1", "c1@cravedash.com", "CUSTOMER");
        String ownerToken = jwtTokenProvider.generateAccessToken(2L, "owner1", "o1@cravedash.com", "RESTAURANT_OWNER");
        String driverToken = jwtTokenProvider.generateAccessToken(4L, "driver1", "d1@cravedash.com", "DELIVERY_AGENT");

        RestaurantFulfillmentResponse mockFulfillment = new RestaurantFulfillmentResponse(
                1L,
                "Spice Route Kitchen",
                25,
                new BigDecimal("725.00"),
                List.of(
                        new ValidatedOrderItem(1L, "Paneer Tikka Masala", new BigDecimal("320.00"), 2, new BigDecimal("640.00")),
                        new ValidatedOrderItem(3L, "Garlic Butter Naan", new BigDecimal("85.00"), 1, new BigDecimal("85.00"))
                ),
                new PaymentProcessResponse(55L, "TXN-ORDER-55", "ORD-ANY", new BigDecimal("725.00"), "UPI", "SUCCESS", null)
        );
        when(restaurantServiceClient.fulfillOrder(eq(1L), any(RestaurantFulfillmentRequest.class)))
                .thenReturn(ApiResponse.ok("Fulfilled", mockFulfillment));

        PlaceOrderRequest orderReq = new PlaceOrderRequest(
                1L, "742 Evergreen Terrace, Bengaluru", "Less spicy please", "UPI", false,
                List.of(new OrderItemRequest(1L, 2), new OrderItemRequest(3L, 1)));

        // Place multi-item order
        MvcResult createResult = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderReq)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("X-Handled-By-Instance"))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.totalAmount").value(725.00))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andReturn();

        Long orderId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Full PUT update of delivery address & special instructions before dispatch
        mockMvc.perform(put("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateOrderDetailsRequest("100 Indiranagar Main Rd, Bengaluru", "Call on arrival"))))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Handled-By-Instance"))
                .andExpect(jsonPath("$.data.deliveryAddress").value("100 Indiranagar Main Rd, Bengaluru"));

        // Advance workflow: CONFIRMED -> PREPARING -> READY_FOR_PICKUP -> OUT_FOR_DELIVERY -> DELIVERED
        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateOrderStatusRequest(OrderStatus.PREPARING, "Chef started cooking"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PREPARING"));

        mockMvc.perform(patch("/api/orders/" + orderId + "/assign-delivery")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeliveryRequest("driver1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deliveryAgentUsername").value("driver1"));

        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateOrderStatusRequest(OrderStatus.READY_FOR_PICKUP, "Packed and sealed"))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateOrderStatusRequest(OrderStatus.OUT_FOR_DELIVERY, "Picked up by driver1"))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateOrderStatusRequest(OrderStatus.DELIVERED, "Handed to customer"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        // Track order timeline (CREATED, CONFIRMED, PUT update, PREPARING, driver assigned, READY_FOR_PICKUP, OUT_FOR_DELIVERY, DELIVERED)
        mockMvc.perform(get("/api/orders/" + orderId + "/track")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentStatus").value("DELIVERED"))
                .andExpect(jsonPath("$.data.timeline.length()").value(8));

        // Admin DELETE order (204 No Content)
        String adminToken = jwtTokenProvider.generateAccessToken(1L, "admin", "admin@cravedash.com", "ADMIN");
        mockMvc.perform(delete("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent())
                .andExpect(header().exists("X-Handled-By-Instance"));
    }

    @Test
    void shouldCancelOrderAndTriggerCompensatingStockReleaseAndRefund() throws Exception {
        String customerToken = jwtTokenProvider.generateAccessToken(3L, "customer1", "c1@cravedash.com", "CUSTOMER");

        RestaurantFulfillmentResponse mockFulfillment = new RestaurantFulfillmentResponse(
                1L, "Spice Route Kitchen", 25, new BigDecimal("320.00"),
                List.of(new ValidatedOrderItem(1L, "Paneer Tikka Masala", new BigDecimal("320.00"), 1, new BigDecimal("320.00"))),
                new PaymentProcessResponse(77L, "TXN-ORDER-77", "ORD-CANCEL", new BigDecimal("320.00"), "UPI", "SUCCESS", null)
        );
        when(restaurantServiceClient.fulfillOrder(eq(1L), any())).thenReturn(ApiResponse.ok("OK", mockFulfillment));
        when(restaurantServiceClient.releaseStock(eq(1L), any())).thenReturn(ApiResponse.ok("Released", null));
        when(paymentServiceClient.refundPayment(eq(77L), any())).thenReturn(ApiResponse.ok("Refunded", Map.of("status", "REFUNDED")));

        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlaceOrderRequest(
                                1L, "MG Road", null, "UPI", false, List.of(new OrderItemRequest(1L, 1))))))
                .andExpect(status().isCreated())
                .andReturn();

        Long orderId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CancelOrderRequest("Changed my mind"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("REFUNDED"));

        verify(restaurantServiceClient).releaseStock(eq(1L), any(StockReleaseRequest.class));
        verify(paymentServiceClient).refundPayment(eq(77L), any(RefundRequest.class));
    }
}
