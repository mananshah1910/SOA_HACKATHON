package com.cravedash.order.contract;

import com.cravedash.common.contract.InterServiceContracts.*;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Consumer Contract Test: ORDER-SERVICE consuming RESTAURANT-SERVICE Contract Stub")
class RestaurantConsumerContractTest {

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
    void shouldConformToRestaurantFulfillmentContractOverHttp() throws Exception {
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedPayload = new AtomicReference<>();

        String producerContractStub = """
                {
                  "success": true,
                  "message": "Order validated and payment processed via Restaurant Service.",
                  "data": {
                    "restaurantId": 1,
                    "restaurantName": "Spice Route Kitchen",
                    "estimatedDeliveryMinutes": 25,
                    "totalAmount": 640.00,
                    "validatedItems": [
                      {
                        "menuItemId": 1,
                        "itemName": "Paneer Tikka Masala",
                        "unitPrice": 320.00,
                        "quantity": 2,
                        "lineTotal": 640.00
                      }
                    ],
                    "payment": {
                      "paymentId": 501,
                      "transactionReference": "TXN-CONTRACT-501",
                      "orderNumber": "ORD-CONTRACT-900",
                      "amount": 640.00,
                      "paymentMethod": "UPI",
                      "status": "SUCCESS",
                      "failureReason": null
                    }
                  }
                }
                """;

        stubServer.createContext("/api/restaurants/1/fulfill-order", exchange -> {
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            capturedPayload.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = producerContractStub.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        stubServer.start();

        RestClient client = RestClient.builder().baseUrl("http://localhost:" + port).build();
        RestaurantFulfillmentRequest req = new RestaurantFulfillmentRequest(
                "ORD-CONTRACT-900", 3L, "UPI", "PAY-ORD-CONTRACT-900", false,
                List.of(new OrderItemRequest(1L, 2)));

        String rawResponse = client.post()
                .uri("/api/restaurants/1/fulfill-order")
                .header("Authorization", "Bearer order-consumer-jwt")
                .header("Content-Type", "application/json")
                .body(req)
                .retrieve()
                .body(String.class);

        ApiResponse<RestaurantFulfillmentResponse> parsed = objectMapper.readValue(
                rawResponse, new TypeReference<>() {});

        assertEquals("Bearer order-consumer-jwt", capturedAuth.get());
        assertTrue(capturedPayload.get().contains("\"orderNumber\":\"ORD-CONTRACT-900\""));
        assertTrue(parsed.isSuccess());
        assertEquals("Spice Route Kitchen", parsed.getData().restaurantName());
        assertEquals(1, parsed.getData().validatedItems().size());
        assertEquals("SUCCESS", parsed.getData().payment().status());
        assertEquals("TXN-CONTRACT-501", parsed.getData().payment().transactionReference());
        assertEquals(0, new BigDecimal("640.00").compareTo(parsed.getData().totalAmount()));
    }
}
