package com.cravedash.payment.contract;

import com.cravedash.common.security.JwtTokenProvider;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:payment_contract_test;DB_CLOSE_DELAY=-1"
})
@DisplayName("Producer Contract Test: PAYMENT-SERVICE -> RESTAURANT-SERVICE & ORDER-SERVICE")
class PaymentProducerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldFulfillPaymentProcessAndRefundContract() throws Exception {
        JsonNode contract = objectMapper.readTree(
                new ClassPathResource("contracts/payment-process-contract.json").getInputStream());
        String jwt = jwtTokenProvider.generateAccessToken(3L, "customer1", "customer1@cravedash.com", "CUSTOMER");

        // 1. Verify POST /api/payments/process producer contract
        JsonNode processSpec = contract.path("process");
        MvcResult processResult = mockMvc.perform(post(processSpec.path("path").asText())
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(processSpec.path("request"))))
                .andExpect(status().is(processSpec.path("expectedStatus").asInt()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentId", greaterThan(0)))
                .andExpect(jsonPath("$.data.transactionReference", matchesPattern("^TXN-[A-Z0-9-]+$")))
                .andExpect(jsonPath("$.data.orderNumber").value("ORD-CONTRACT-001"))
                .andExpect(jsonPath("$.data.amount").value(640.00))
                .andExpect(jsonPath("$.data.paymentMethod").value("UPI"))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andReturn();

        long paymentId = objectMapper.readTree(processResult.getResponse().getContentAsString())
                .path("data").path("paymentId").asLong();

        // 2. Verify POST /api/payments/{id}/refund producer contract
        JsonNode refundSpec = contract.path("refund");
        String refundPath = refundSpec.path("pathTemplate").asText().replace("{id}", String.valueOf(paymentId));
        mockMvc.perform(post(refundPath)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refundSpec.path("request"))))
                .andExpect(status().is(refundSpec.path("expectedStatus").asInt()))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value(refundSpec.path("expectedPaymentStatus").asText()))
                .andExpect(jsonPath("$.data.orderNumber").value("ORD-CONTRACT-001"));
    }
}
