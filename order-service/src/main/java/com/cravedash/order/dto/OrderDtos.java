package com.cravedash.order.dto;

import com.cravedash.common.contract.InterServiceContracts.OrderItemRequest;
import com.cravedash.order.entity.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record PlaceOrderRequest(
            @NotNull(message = "restaurantId is required")
            Long restaurantId,

            @NotBlank(message = "deliveryAddress is required")
            String deliveryAddress,

            String specialInstructions,

            @NotBlank(message = "paymentMethod is required")
            String paymentMethod,

            boolean simulatePaymentFailure,

            @NotEmpty(message = "At least one menu item is required")
            @Valid
            List<OrderItemRequest> items
    ) {
    }

    public record UpdateOrderStatusRequest(
            @NotNull(message = "status is required")
            OrderStatus status,

            String remarks
    ) {
    }

    public record UpdateOrderDetailsRequest(
            @NotBlank(message = "deliveryAddress is required")
            String deliveryAddress,

            String specialInstructions
    ) {
    }

    public record AssignDeliveryRequest(
            @NotBlank(message = "deliveryAgentUsername is required")
            String deliveryAgentUsername
    ) {
    }

    public record CancelOrderRequest(
            String reason
    ) {
    }

    public record OrderItemResponse(
            Long menuItemId,
            String itemName,
            BigDecimal unitPrice,
            Integer quantity,
            BigDecimal lineTotal
    ) {
    }

    public record StatusHistoryResponse(
            OrderStatus status,
            String remarks,
            String updatedBy,
            Instant timestamp
    ) {
    }

    public record OrderResponse(
            Long id,
            String orderNumber,
            Long customerId,
            String customerUsername,
            Long restaurantId,
            String restaurantName,
            String deliveryAddress,
            String specialInstructions,
            OrderStatus status,
            BigDecimal totalAmount,
            String paymentMethod,
            Long paymentId,
            String paymentStatus,
            String transactionReference,
            String deliveryAgentUsername,
            Integer estimatedDeliveryMinutes,
            String handledByInstance,
            List<OrderItemResponse> items,
            List<StatusHistoryResponse> statusHistory,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record OrderTrackingResponse(
            Long orderId,
            String orderNumber,
            String restaurantName,
            OrderStatus currentStatus,
            String paymentStatus,
            String deliveryAgentUsername,
            Integer estimatedDeliveryMinutes,
            String deliveryAddress,
            String servedByInstance,
            List<StatusHistoryResponse> timeline
    ) {
    }

    public record InstanceInfoResponse(
            String serviceName,
            String instanceId,
            int port
    ) {
    }
}
