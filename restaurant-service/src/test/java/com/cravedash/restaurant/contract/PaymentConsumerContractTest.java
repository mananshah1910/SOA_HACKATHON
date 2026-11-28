package com.cravedash.restaurant.contract;

import com.cravedash.common.contract.InterServiceContracts.PaymentProcessRequest;
import com.cravedash.common.contract.InterServiceContracts.PaymentProcessResponse;
import com.cravedash.common.dto.ApiResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Consumer Contract Test: RESTAURANT-SERVICE consuming PAYMENT-SERVICE Contract Stub")
class PaymentConsumerContractTest {

    private HttpServer stubServer;
    private int port;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void startStub() throws Exception {
        stubServer = HttpServer.create(new InetSocketAddress(0), 0);
        port = stubServer.getAddress().getPort();
    }

    @AfterEach
    void stopStub() {
        if (stubServer != null) {
            stubServer.stop(0);
        }
    }

    @Test
    void shouldDeserializePaymentProducerContractOverHttp() throws Exception {
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        String contractResponseJson = """
                {
                  "success": true,
                  "message": "Payment processed successfully.",
                  "data": {
                    "paymentId": 42,
                    "transactionReference": "TXN-STUB-4200",
                    "orderNumber": "ORD-CONSUMER-01",
                    "amount": 640.00,
                    "paymentMethod": "UPI",
                    "status": "SUCCESS",
                    "failureReason": null
                  }
                }
                """;

        stubServer.createContext("/api/payments/process", exchange -> {
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = contractResponseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(201, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        stubServer.start();

        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port).build();
        PaymentProcessRequest req = new PaymentProcessRequest(
                "ORD-CONSUMER-01", 3L, 1L, new BigDecimal("640.00"), "UPI", "PAY-ORD-CONSUMER-01", false);

        String rawResponse = client.post()
                .uri("/api/payments/process")
                .header("Authorization", "Bearer contract-jwt-token")
                .header("Content-Type", "application/json")
                .body(req)
                .retrieve()
                .body(String.class);

        ApiResponse<PaymentProcessResponse> parsed = objectMapper.readValue(
                rawResponse, new TypeReference<>() {});

        assertEquals("Bearer contract-jwt-token", capturedAuth.get());
        assertTrue(capturedBody.get().contains("\"idempotencyKey\":\"PAY-ORD-CONSUMER-01\""));
        assertTrue(parsed.isSuccess());
        assertNotNull(parsed.getData());
        assertEquals(42L, parsed.getData().paymentId());
        assertEquals("TXN-STUB-4200", parsed.getData().transactionReference());
        assertEquals("SUCCESS", parsed.getData().status());
        assertEquals(0, new BigDecimal("640.00").compareTo(parsed.getData().amount()));
    }
}
