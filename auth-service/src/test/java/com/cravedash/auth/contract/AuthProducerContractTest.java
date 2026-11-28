package com.cravedash.auth.contract;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "cravedash.mail.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:auth_contract_test;DB_CLOSE_DELAY=-1"
})
@DisplayName("Producer Contract Test: AUTH-SERVICE -> API-GATEWAY & Downstream Services")
class AuthProducerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldFulfillAuthLoginAndValidateContract() throws Exception {
        JsonNode contract = objectMapper.readTree(
                new ClassPathResource("contracts/auth-token-contract.json").getInputStream());

        String loginPath = contract.path("login").path("path").asText();
        String loginRequestJson = objectMapper.writeValueAsString(contract.path("login").path("request"));

        MvcResult loginResult = mockMvc.perform(post(loginPath)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequestJson))
                .andExpect(status().is(contract.path("login").path("expectedStatus").asInt()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken", matchesPattern("^[A-Za-z0-9-_]+\\.[A-Za-z0-9-_]+\\.[A-Za-z0-9-_]+$")))
                .andExpect(jsonPath("$.data.refreshToken", not(emptyOrNullString())))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresInMs", greaterThan(0)))
                .andExpect(jsonPath("$.data.user.id", greaterThan(0)))
                .andExpect(jsonPath("$.data.user.username").value("customer1"))
                .andExpect(jsonPath("$.data.user.email").value("customer1@cravedash.com"))
                .andExpect(jsonPath("$.data.user.role").value("CUSTOMER"))
                .andReturn();

        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        String validatePath = contract.path("validate").path("path").asText();
        mockMvc.perform(get(validatePath)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().is(contract.path("validate").path("expectedStatus").asInt()))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(contract.path("validate").path("expectedResponse").path("valid").asBoolean()))
                .andExpect(jsonPath("$.data.username").value(contract.path("validate").path("expectedResponse").path("username").asText()))
                .andExpect(jsonPath("$.data.role").value(contract.path("validate").path("expectedResponse").path("role").asText()))
                .andExpect(jsonPath("$.data.userId", greaterThan(0)));
    }
}
