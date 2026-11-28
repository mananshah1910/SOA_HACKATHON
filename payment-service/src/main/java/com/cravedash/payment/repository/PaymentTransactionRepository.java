package com.cravedash.payment.repository;

import com.cravedash.payment.entity.PaymentStatus;
import com.cravedash.payment.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);
    Optional<PaymentTransaction> findByOrderNumber(String orderNumber);
    List<PaymentTransaction> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<PaymentTransaction> findByRestaurantIdOrderByCreatedAtDesc(Long restaurantId);
    List<PaymentTransaction> findByStatus(PaymentStatus status);
}
