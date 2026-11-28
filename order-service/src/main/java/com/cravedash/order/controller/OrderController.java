package com.cravedash.order.controller;

import com.cravedash.common.dto.ApiResponse;
import com.cravedash.order.dto.OrderDtos.*;
import com.cravedash.order.entity.OrderStatus;
import com.cravedash.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> placeOrder(
            @Valid @RequestBody PlaceOrderRequest request,
            Authentication authentication) {
        Long customerId = extractUserId(authentication);
        OrderResponse order = orderService.placeOrder(request, customerId, authentication.getName());
        boolean confirmed = order.status() == OrderStatus.CONFIRMED;
        HttpStatus status = confirmed ? HttpStatus.CREATED : HttpStatus.PAYMENT_REQUIRED;
        String message = confirmed
                ? "Order placed and payment confirmed successfully."
                : "Order created in PAYMENT_FAILED state; reserved stock released.";

        return ResponseEntity.status(status)
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(new ApiResponse<>(confirmed, message, order, null, orderService.getInstanceId()));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<OrderResponse>>> listOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Long restaurantId,
            Authentication authentication) {
        Long userId = extractUserId(authentication);
        String role = extractRole(authentication);
        List<OrderResponse> orders = orderService.listOrders(userId, authentication.getName(), role, status, restaurantId);
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(ApiResponse.ok("Orders retrieved.", orders, orderService.getInstanceId()));
    }

    @GetMapping("/instance-info")
    public ResponseEntity<ApiResponse<InstanceInfoResponse>> instanceInfo() {
        InstanceInfoResponse info = orderService.getInstanceInfo();
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", info.instanceId())
                .body(ApiResponse.ok("Order Service instance info retrieved.", info, info.instanceId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<OrderResponse>> getOrder(
            @PathVariable Long id,
            Authentication authentication) {
        OrderResponse order = orderService.getOrderById(id, extractUserId(authentication), extractRole(authentication));
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(ApiResponse.ok("Order details retrieved.", order, orderService.getInstanceId()));
    }

    @GetMapping("/{id}/track")
    public ResponseEntity<ApiResponse<OrderTrackingResponse>> trackOrder(
            @PathVariable Long id,
            Authentication authentication) {
        OrderTrackingResponse tracking = orderService.trackOrder(id, extractUserId(authentication), extractRole(authentication));
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(ApiResponse.ok("Order tracking status retrieved.", tracking, orderService.getInstanceId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> updateOrderDetails(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOrderDetailsRequest request,
            Authentication authentication) {
        OrderResponse updated = orderService.updateOrderDetails(
                id, request, extractUserId(authentication), authentication.getName(), extractRole(authentication));
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(ApiResponse.ok("Order details updated successfully.", updated, orderService.getInstanceId()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'DELIVERY_AGENT', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOrderStatusRequest request,
            Authentication authentication) {
        OrderResponse updated = orderService.updateOrderStatus(id, request, authentication.getName());
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(ApiResponse.ok("Order status updated.", updated, orderService.getInstanceId()));
    }

    @PatchMapping("/{id}/assign-delivery")
    @PreAuthorize("hasAnyRole('RESTAURANT_OWNER', 'DELIVERY_AGENT', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> assignDelivery(
            @PathVariable Long id,
            @Valid @RequestBody AssignDeliveryRequest request,
            Authentication authentication) {
        OrderResponse updated = orderService.assignDeliveryAgent(id, request.deliveryAgentUsername(), authentication.getName());
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(ApiResponse.ok("Delivery partner assigned.", updated, orderService.getInstanceId()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderResponse>> cancelOrder(
            @PathVariable Long id,
            @RequestBody(required = false) CancelOrderRequest request,
            Authentication authentication) {
        String reason = request != null ? request.reason() : null;
        OrderResponse cancelled = orderService.cancelOrder(
                id, reason, extractUserId(authentication), authentication.getName(), extractRole(authentication));
        return ResponseEntity.ok()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .body(ApiResponse.ok("Order cancelled successfully.", cancelled, orderService.getInstanceId()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteOrder(@PathVariable Long id) {
        orderService.deleteOrder(id);
        return ResponseEntity.noContent()
                .header("X-Handled-By-Instance", orderService.getInstanceId())
                .build();
    }

    private Long extractUserId(Authentication authentication) {
        Object details = authentication.getDetails();
        if (details instanceof Number num) {
            return num.longValue();
        }
        if (details != null) {
            try {
                return Long.parseLong(details.toString());
            } catch (NumberFormatException ignored) {
            }
        }
        return 0L;
    }

    private String extractRole(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                .findFirst()
                .orElse("CUSTOMER");
    }
}
