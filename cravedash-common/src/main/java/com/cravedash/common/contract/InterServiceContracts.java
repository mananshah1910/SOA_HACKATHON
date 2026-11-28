package com.cravedash.common.contract;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public final class InterServiceContracts {

    private InterServiceContracts() {
    }

    public record OrderItemRequest(
            @NotNull(message = "menuItemId is required") Long menuItemId,
            @NotNull(message = "quantity is required") @Min(value = 1, message = "quantity must be at least 1") Integer quantity
    ) {
    }

    public record RestaurantFulfillmentRequest(
            @NotBlank String orderNumber,
            @NotNull Long customerId,
            @NotBlank String paymentMethod,
            @NotBlank String idempotencyKey,
            boolean simulatePaymentFailure,
            @NotEmpty @Valid List<OrderItemRequest> items
    ) {
    }

    public record ValidatedOrderItem(
            Long menuItemId,
            String itemName,
            BigDecimal unitPrice,
            Integer quantity,
            BigDecimal lineTotal
    ) {
    }

    public record PaymentProcessRequest(
            @NotBlank String orderNumber,
            @NotNull Long customerId,
            @NotNull Long restaurantId,
            @NotNull BigDecimal amount,
            @NotBlank String paymentMethod,
            @NotBlank String idempotencyKey,
            boolean simulateFailure
    ) {
    }

    public record PaymentProcessResponse(
            Long paymentId,
            String transactionReference,
            String orderNumber,
            BigDecimal amount,
            String paymentMethod,
            String status,
            String failureReason
    ) {
    }

    public record RestaurantFulfillmentResponse(
            Long restaurantId,
            String restaurantName,
            Integer estimatedDeliveryMinutes,
            BigDecimal totalAmount,
            List<ValidatedOrderItem> validatedItems,
            PaymentProcessResponse payment
    ) {
    }

    public record StockReleaseRequest(
            @NotBlank String orderNumber,
            @NotEmpty @Valid List<OrderItemRequest> items
    ) {
    }

    public record RefundRequest(
            @NotBlank String reason
    ) {
    }
}
