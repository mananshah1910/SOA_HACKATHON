package com.cravedash.payment.service;

import com.cravedash.common.contract.InterServiceContracts.PaymentProcessRequest;
import com.cravedash.common.contract.InterServiceContracts.PaymentProcessResponse;
import com.cravedash.common.exception.BusinessValidationException;
import com.cravedash.common.exception.ResourceNotFoundException;
import com.cravedash.payment.dto.PaymentDtos.PaymentDetailsResponse;
import com.cravedash.payment.entity.PaymentMethod;
import com.cravedash.payment.entity.PaymentStatus;
import com.cravedash.payment.entity.PaymentTransaction;
import com.cravedash.payment.repository.PaymentTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {

    private static final BigDecimal MAX_SINGLE_TXN_AMOUNT = new BigDecimal("100000.00");

    private final PaymentTransactionRepository paymentRepository;

    public PaymentService(PaymentTransactionRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public PaymentProcessResponse processPayment(PaymentProcessRequest request) {
        var existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey());
        if (existing.isPresent()) {
            return toProcessResponse(existing.get());
        }

        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessValidationException("Payment amount must be greater than zero.");
        }

        PaymentMethod method;
        try {
            method = PaymentMethod.valueOf(request.paymentMethod().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BusinessValidationException("Unsupported payment method: " + request.paymentMethod()
                    + ". Allowed: UPI, CREDIT_CARD, DEBIT_CARD, WALLET, COD.");
        }

        PaymentTransaction txn = new PaymentTransaction();
        txn.setTransactionReference("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        txn.setIdempotencyKey(request.idempotencyKey());
        txn.setOrderNumber(request.orderNumber());
        txn.setCustomerId(request.customerId());
        txn.setRestaurantId(request.restaurantId());
        txn.setAmount(request.amount());
        txn.setCurrency("INR");
        txn.setPaymentMethod(method);

        if (request.simulateFailure()) {
            txn.setStatus(PaymentStatus.FAILED);
            txn.setFailureReason("Payment declined by issuing bank (simulated failure).");
        } else if (request.amount().compareTo(MAX_SINGLE_TXN_AMOUNT) > 0) {
            txn.setStatus(PaymentStatus.FAILED);
            txn.setFailureReason("Transaction amount exceeds single-order limit of 100000.00 INR.");
        } else {
            txn.setStatus(PaymentStatus.SUCCESS);
            txn.setFailureReason(null);
        }

        PaymentTransaction saved = paymentRepository.save(txn);
        return toProcessResponse(saved);
    }

    @Transactional(readOnly = true)
    public PaymentDetailsResponse getPaymentById(Long id) {
        PaymentTransaction txn = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));
        return toDetailsResponse(txn);
    }

    @Transactional(readOnly = true)
    public PaymentDetailsResponse getPaymentByOrderNumber(String orderNumber) {
        PaymentTransaction txn = paymentRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for order: " + orderNumber));
        return toDetailsResponse(txn);
    }

    @Transactional(readOnly = true)
    public List<PaymentDetailsResponse> getPaymentsByCustomer(Long customerId) {
        return paymentRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(this::toDetailsResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentDetailsResponse> listAllPayments() {
        return paymentRepository.findAll().stream()
                .map(this::toDetailsResponse)
                .toList();
    }

    @Transactional
    public PaymentDetailsResponse refundPayment(Long id, String reason) {
        PaymentTransaction txn = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));

        if (txn.getStatus() == PaymentStatus.REFUNDED) {
            return toDetailsResponse(txn);
        }
        if (txn.getStatus() != PaymentStatus.SUCCESS) {
            throw new BusinessValidationException("Only SUCCESS payments can be refunded. Current status: " + txn.getStatus());
        }

        txn.setStatus(PaymentStatus.REFUNDED);
        txn.setFailureReason("Refunded: " + reason);
        return toDetailsResponse(paymentRepository.save(txn));
    }

    private PaymentProcessResponse toProcessResponse(PaymentTransaction txn) {
        return new PaymentProcessResponse(
                txn.getId(),
                txn.getTransactionReference(),
                txn.getOrderNumber(),
                txn.getAmount(),
                txn.getPaymentMethod().name(),
                txn.getStatus().name(),
                txn.getFailureReason()
        );
    }

    private PaymentDetailsResponse toDetailsResponse(PaymentTransaction txn) {
        return new PaymentDetailsResponse(
                txn.getId(),
                txn.getTransactionReference(),
                txn.getIdempotencyKey(),
                txn.getOrderNumber(),
                txn.getCustomerId(),
                txn.getRestaurantId(),
                txn.getAmount(),
                txn.getCurrency(),
                txn.getPaymentMethod(),
                txn.getStatus(),
                txn.getFailureReason(),
                txn.getCreatedAt(),
                txn.getUpdatedAt()
        );
    }
}
