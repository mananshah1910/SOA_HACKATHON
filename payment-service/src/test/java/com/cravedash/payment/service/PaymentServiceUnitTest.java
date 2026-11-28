package com.cravedash.payment.service;

import com.cravedash.common.contract.InterServiceContracts.PaymentProcessRequest;
import com.cravedash.common.exception.BusinessValidationException;
import com.cravedash.payment.entity.PaymentMethod;
import com.cravedash.payment.entity.PaymentStatus;
import com.cravedash.payment.entity.PaymentTransaction;
import com.cravedash.payment.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceUnitTest {

    @Mock
    private PaymentTransactionRepository repository;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(repository);
    }

    @Test
    void shouldReturnExistingTransactionForDuplicateIdempotencyKey() {
        PaymentTransaction existing = new PaymentTransaction();
        existing.setId(7L);
        existing.setTransactionReference("TXN-EXISTING");
        existing.setOrderNumber("ORD-1");
        existing.setAmount(new BigDecimal("500.00"));
        existing.setPaymentMethod(PaymentMethod.UPI);
        existing.setStatus(PaymentStatus.SUCCESS);

        when(repository.findByIdempotencyKey("KEY-1")).thenReturn(Optional.of(existing));

        var response = paymentService.processPayment(new PaymentProcessRequest(
                "ORD-1", 1L, 1L, new BigDecimal("500.00"), "UPI", "KEY-1", false));

        assertEquals(7L, response.paymentId());
        assertEquals("TXN-EXISTING", response.transactionReference());
        verify(repository, never()).save(any());
    }

    @Test
    void shouldRecordFailedPaymentWhenSimulatedFailureRequested() {
        when(repository.findByIdempotencyKey("KEY-FAIL")).thenReturn(Optional.empty());
        when(repository.save(any(PaymentTransaction.class))).thenAnswer(inv -> {
            PaymentTransaction t = inv.getArgument(0);
            t.setId(8L);
            return t;
        });

        var response = paymentService.processPayment(new PaymentProcessRequest(
                "ORD-2", 1L, 1L, new BigDecimal("250.00"), "CREDIT_CARD", "KEY-FAIL", true));

        assertEquals("FAILED", response.status());
        assertNotNull(response.failureReason());
    }

    @Test
    void shouldRejectRefundForNonSuccessfulPayment() {
        PaymentTransaction failed = new PaymentTransaction();
        failed.setId(9L);
        failed.setStatus(PaymentStatus.FAILED);
        when(repository.findById(9L)).thenReturn(Optional.of(failed));

        assertThrows(BusinessValidationException.class, () -> paymentService.refundPayment(9L, "Order cancelled"));
    }
}
