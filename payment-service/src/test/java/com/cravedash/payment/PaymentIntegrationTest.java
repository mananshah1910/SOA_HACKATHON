package com.cravedash.payment;

import com.cravedash.common.contract.InterServiceContracts.PaymentProcessRequest;
import com.cravedash.common.contract.InterServiceContracts.RefundRequest;
import com.cravedash.common.security.JwtTokenProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:payment_integration_test;DB_CLOSE_DELAY=-1"
})
class PaymentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldProcessQueryAndRefundPaymentWithJwtSecurity() throws Exception {
        String token = jwtTokenProvider.generateAccessToken(10L, "customer1", "c1@cravedash.com", "CUSTOMER");

        PaymentProcessRequest req = new PaymentProcessRequest(
                "ORD-INT-100", 10L, 1L, new BigDecimal("745.00"), "UPI", "IDEMP-INT-100", false);

        // Unauthenticated call must fail with 401
        mockMvc.perform(post("/api/payments/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());

        // Authenticated payment succeeds
        MvcResult result = mockMvc.perform(post("/api/payments/process")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andReturn();

        Long paymentId = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("paymentId").asLong();

        // Lookup by order number
        mockMvc.perform(get("/api/payments/order/ORD-INT-100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value(745.00));

        // Refund payment
        mockMvc.perform(post("/api/payments/" + paymentId + "/refund")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefundRequest("Customer requested cancellation"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"));
    }
}
