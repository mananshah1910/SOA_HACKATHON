package com.cravedash.order.repository;

import com.cravedash.order.entity.FoodOrder;
import com.cravedash.order.entity.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FoodOrderRepository extends JpaRepository<FoodOrder, Long> {
    Optional<FoodOrder> findByOrderNumber(String orderNumber);
    List<FoodOrder> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<FoodOrder> findByRestaurantIdOrderByCreatedAtDesc(Long restaurantId);
    List<FoodOrder> findByDeliveryAgentUsernameOrderByCreatedAtDesc(String deliveryAgentUsername);
    List<FoodOrder> findByStatusOrderByCreatedAtDesc(OrderStatus status);
}
