package com.cravedash.order.service;

import com.cravedash.common.contract.InterServiceContracts.*;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.common.exception.BusinessValidationException;
import com.cravedash.common.exception.ResourceNotFoundException;
import com.cravedash.common.exception.ServiceIntegrationException;
import com.cravedash.order.client.PaymentServiceClient;
import com.cravedash.order.client.RestaurantServiceClient;
import com.cravedash.order.dto.OrderDtos.*;
import com.cravedash.order.entity.FoodOrder;
import com.cravedash.order.entity.OrderItem;
import com.cravedash.order.entity.OrderStatus;
import com.cravedash.order.entity.OrderStatusHistory;
import com.cravedash.order.repository.FoodOrderRepository;
import feign.FeignException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final FoodOrderRepository orderRepository;
    private final RestaurantServiceClient restaurantServiceClient;
    private final PaymentServiceClient paymentServiceClient;
    private final String applicationName;
    private final int serverPort;
    private final String instanceId;

    public OrderService(FoodOrderRepository orderRepository,
                        RestaurantServiceClient restaurantServiceClient,
                        PaymentServiceClient paymentServiceClient,
                        @Value("${spring.application.name:ORDER-SERVICE}") String applicationName,
                        @Value("${server.port:8083}") int serverPort,
                        @Value("${eureka.instance.instance-id:ORDER-SERVICE:8083}") String instanceId) {
        this.orderRepository = orderRepository;
        this.restaurantServiceClient = restaurantServiceClient;
        this.paymentServiceClient = paymentServiceClient;
        this.applicationName = applicationName;
        this.serverPort = serverPort;
        this.instanceId = instanceId;
    }

    /**
     * Orchestrates Order -> Restaurant -> Payment flow:
     * 1. Generates order number & idempotency key
     * 2. Invokes Restaurant Service via Eureka-backed load-balanced Feign client
     *    (which validates availability, reserves stock, and settles payment with Payment Service)
     * 3. Persists FoodOrder, OrderItems, and OrderStatusHistory transactionally
     */
    @Transactional
    public OrderResponse placeOrder(PlaceOrderRequest request, Long customerId, String customerUsername) {
        String orderNumber = "ORD-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
        String idempotencyKey = "PAY-" + orderNumber;

        RestaurantFulfillmentRequest fulfillmentReq = new RestaurantFulfillmentRequest(
                orderNumber,
                customerId,
                request.paymentMethod(),
                idempotencyKey,
                request.simulatePaymentFailure(),
                request.items()
        );

        RestaurantFulfillmentResponse fulfillment;
        try {
            ApiResponse<RestaurantFulfillmentResponse> apiResp =
                    restaurantServiceClient.fulfillOrder(request.restaurantId(), fulfillmentReq);
            if (apiResp == null || apiResp.getData() == null) {
                throw new ServiceIntegrationException("Empty response from Restaurant Service.");
            }
            fulfillment = apiResp.getData();
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Restaurant or menu item not found: " + extractMessage(ex));
        } catch (FeignException.BadRequest ex) {
            throw new BusinessValidationException("Order validation failed at Restaurant Service: " + extractMessage(ex));
        } catch (FeignException ex) {
            throw new ServiceIntegrationException("Inter-service call to Restaurant/Payment failed: " + extractMessage(ex), ex);
        }

        FoodOrder order = new FoodOrder();
        order.setOrderNumber(orderNumber);
        order.setCustomerId(customerId);
        order.setCustomerUsername(customerUsername);
        order.setRestaurantId(fulfillment.restaurantId());
        order.setRestaurantName(fulfillment.restaurantName());
        order.setDeliveryAddress(request.deliveryAddress().trim());
        order.setSpecialInstructions(request.specialInstructions());
        order.setTotalAmount(fulfillment.totalAmount());
        order.setPaymentMethod(request.paymentMethod().trim().toUpperCase());
        order.setEstimatedDeliveryMinutes(fulfillment.estimatedDeliveryMinutes());
        order.setHandledByInstance(instanceId);

        for (ValidatedOrderItem vItem : fulfillment.validatedItems()) {
            OrderItem oi = new OrderItem();
            oi.setMenuItemId(vItem.menuItemId());
            oi.setItemName(vItem.itemName());
            oi.setUnitPrice(vItem.unitPrice());
            oi.setQuantity(vItem.quantity());
            oi.setLineTotal(vItem.lineTotal());
            order.addItem(oi);
        }

        order.addStatusEvent(OrderStatus.CREATED, "Order initiated and validated against restaurant menu.", customerUsername);

        PaymentProcessResponse payment = fulfillment.payment();
        if (payment != null) {
            order.setPaymentId(payment.paymentId());
            order.setPaymentStatus(payment.status());
            order.setTransactionReference(payment.transactionReference());
        }

        if (payment != null && "SUCCESS".equalsIgnoreCase(payment.status())) {
            order.setStatus(OrderStatus.CONFIRMED);
            order.addStatusEvent(OrderStatus.CONFIRMED,
                    "Payment succeeded (" + payment.transactionReference() + "). Order sent to kitchen.",
                    "PAYMENT-SERVICE");
        } else {
            order.setStatus(OrderStatus.PAYMENT_FAILED);
            String reason = payment != null && payment.failureReason() != null
                    ? payment.failureReason()
                    : "Payment could not be completed.";
            order.addStatusEvent(OrderStatus.PAYMENT_FAILED,
                    "Payment failed: " + reason + " Reserved stock has been released.",
                    "PAYMENT-SERVICE");
        }

        FoodOrder saved = orderRepository.save(order);
        return toOrderResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listOrders(Long customerId, String username, String role,
                                          OrderStatus status, Long restaurantId) {
        List<FoodOrder> orders;
        if ("CUSTOMER".equalsIgnoreCase(role)) {
            orders = orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId);
        } else if ("DELIVERY_AGENT".equalsIgnoreCase(role) && status == null && restaurantId == null) {
            orders = orderRepository.findByDeliveryAgentUsernameOrderByCreatedAtDesc(username);
        } else if (restaurantId != null) {
            orders = orderRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId);
        } else if (status != null) {
            orders = orderRepository.findByStatusOrderByCreatedAtDesc(status);
        } else {
            orders = orderRepository.findAll();
        }

        return orders.stream()
                .filter(o -> status == null || o.getStatus() == status)
                .filter(o -> restaurantId == null || o.getRestaurantId().equals(restaurantId))
                .map(this::toOrderResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id, Long customerId, String role) {
        FoodOrder order = findOrderOrThrow(id);
        enforceCustomerOwnership(order, customerId, role);
        return toOrderResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderTrackingResponse trackOrder(Long id, Long customerId, String role) {
        FoodOrder order = findOrderOrThrow(id);
        enforceCustomerOwnership(order, customerId, role);
        return new OrderTrackingResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getRestaurantName(),
                order.getStatus(),
                order.getPaymentStatus(),
                order.getDeliveryAgentUsername(),
                order.getEstimatedDeliveryMinutes(),
                order.getDeliveryAddress(),
                instanceId,
                order.getStatusHistory().stream().map(this::toHistoryResponse).toList()
        );
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long id, UpdateOrderStatusRequest request, String updatedBy) {
        FoodOrder order = findOrderOrThrow(id);
        OrderStatus current = order.getStatus();
        OrderStatus target = request.status();

        if (!current.canTransitionTo(target)) {
            throw new BusinessValidationException(
                    "Invalid order workflow transition from " + current + " to " + target + ".");
        }

        order.setStatus(target);
        String remarks = request.remarks() != null && !request.remarks().isBlank()
                ? request.remarks()
                : "Order status updated to " + target;
        order.addStatusEvent(target, remarks, updatedBy);

        if (target == OrderStatus.OUT_FOR_DELIVERY && order.getEstimatedDeliveryMinutes() != null) {
            order.setEstimatedDeliveryMinutes(Math.max(10, order.getEstimatedDeliveryMinutes() / 2));
        } else if (target == OrderStatus.DELIVERED) {
            order.setEstimatedDeliveryMinutes(0);
        }

        return toOrderResponse(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse updateOrderDetails(Long id, UpdateOrderDetailsRequest request,
                                            Long customerId, String username, String role) {
        FoodOrder order = findOrderOrThrow(id);
        enforceCustomerOwnership(order, customerId, role);

        if (order.getStatus() == OrderStatus.OUT_FOR_DELIVERY
                || order.getStatus() == OrderStatus.DELIVERED
                || order.getStatus() == OrderStatus.CANCELLED
                || order.getStatus() == OrderStatus.PAYMENT_FAILED) {
            throw new BusinessValidationException(
                    "Order delivery details cannot be updated once in status: " + order.getStatus());
        }

        order.setDeliveryAddress(request.deliveryAddress().trim());
        order.setSpecialInstructions(request.specialInstructions());
        order.setHandledByInstance(instanceId);
        order.addStatusEvent(order.getStatus(),
                "Delivery details updated to '" + order.getDeliveryAddress() + "'.", username);

        return toOrderResponse(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse assignDeliveryAgent(Long id, String deliveryAgentUsername, String assignedBy) {
        FoodOrder order = findOrderOrThrow(id);
        if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED
                || order.getStatus() == OrderStatus.PAYMENT_FAILED) {
            throw new BusinessValidationException(
                    "Cannot assign delivery agent to an order in status: " + order.getStatus());
        }
        order.setDeliveryAgentUsername(deliveryAgentUsername.trim());
        order.addStatusEvent(order.getStatus(),
                "Delivery agent '" + deliveryAgentUsername.trim() + "' assigned.", assignedBy);
        return toOrderResponse(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse cancelOrder(Long id, String reason, Long customerId, String username, String role) {
        FoodOrder order = findOrderOrThrow(id);
        enforceCustomerOwnership(order, customerId, role);

        if (!order.getStatus().canTransitionTo(OrderStatus.CANCELLED)) {
            throw new BusinessValidationException(
                    "Order cannot be cancelled once in status: " + order.getStatus());
        }

        String cancelReason = (reason != null && !reason.isBlank()) ? reason : "Cancelled by " + username;

        // Compensating action 1: Release reserved stock at Restaurant Service
        List<OrderItemRequest> releaseItems = order.getItems().stream()
                .map(i -> new OrderItemRequest(i.getMenuItemId(), i.getQuantity()))
                .toList();
        try {
            restaurantServiceClient.releaseStock(
                    order.getRestaurantId(),
                    new StockReleaseRequest(order.getOrderNumber(), releaseItems)
            );
        } catch (Exception ex) {
            throw new ServiceIntegrationException("Failed to release restaurant inventory during cancellation: " + ex.getMessage(), ex);
        }

        // Compensating action 2: Refund payment if payment succeeded
        if (order.getPaymentId() != null && "SUCCESS".equalsIgnoreCase(order.getPaymentStatus())) {
            try {
                paymentServiceClient.refundPayment(order.getPaymentId(), new RefundRequest(cancelReason));
                order.setPaymentStatus("REFUNDED");
            } catch (Exception ex) {
                throw new ServiceIntegrationException("Failed to refund payment during cancellation: " + ex.getMessage(), ex);
            }
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setEstimatedDeliveryMinutes(0);
        order.addStatusEvent(OrderStatus.CANCELLED,
                "Order cancelled (" + cancelReason + "). Inventory released and payment refunded.", username);

        return toOrderResponse(orderRepository.save(order));
    }

    @Transactional
    public void deleteOrder(Long id) {
        FoodOrder order = findOrderOrThrow(id);
        orderRepository.delete(order);
    }

    public InstanceInfoResponse getInstanceInfo() {
        return new InstanceInfoResponse(applicationName, instanceId, serverPort);
    }

    public String getInstanceId() {
        return instanceId;
    }

    private FoodOrder findOrderOrThrow(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + id));
    }

    private void enforceCustomerOwnership(FoodOrder order, Long customerId, String role) {
        if ("CUSTOMER".equalsIgnoreCase(role) && !order.getCustomerId().equals(customerId)) {
            throw new AccessDeniedException("Customers can only access their own orders.");
        }
    }

    private String extractMessage(FeignException ex) {
        String body = ex.contentUTF8();
        return (body != null && !body.isBlank()) ? body : ex.getMessage();
    }

    private OrderResponse toOrderResponse(FoodOrder order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerId(),
                order.getCustomerUsername(),
                order.getRestaurantId(),
                order.getRestaurantName(),
                order.getDeliveryAddress(),
                order.getSpecialInstructions(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getPaymentMethod(),
                order.getPaymentId(),
                order.getPaymentStatus(),
                order.getTransactionReference(),
                order.getDeliveryAgentUsername(),
                order.getEstimatedDeliveryMinutes(),
                order.getHandledByInstance(),
                order.getItems().stream()
                        .map(i -> new OrderItemResponse(
                                i.getMenuItemId(), i.getItemName(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal()))
                        .toList(),
                order.getStatusHistory().stream().map(this::toHistoryResponse).toList(),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }

    private StatusHistoryResponse toHistoryResponse(OrderStatusHistory h) {
        return new StatusHistoryResponse(h.getStatus(), h.getRemarks(), h.getUpdatedBy(), h.getTimestamp());
    }
}
