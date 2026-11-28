package com.cravedash.payment.controller;

import com.cravedash.common.contract.InterServiceContracts.PaymentProcessRequest;
import com.cravedash.common.contract.InterServiceContracts.PaymentProcessResponse;
import com.cravedash.common.contract.InterServiceContracts.RefundRequest;
import com.cravedash.common.dto.ApiResponse;
import com.cravedash.payment.dto.PaymentDtos.PaymentDetailsResponse;
import com.cravedash.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/process")
    public ResponseEntity<ApiResponse<PaymentProcessResponse>> processPayment(
            @Valid @RequestBody PaymentProcessRequest request) {
        PaymentProcessResponse result = paymentService.processPayment(request);
        boolean succeeded = "SUCCESS".equals(result.status());
        HttpStatus status = succeeded ? HttpStatus.CREATED : HttpStatus.OK;
        String message = succeeded
                ? "Payment processed successfully."
                : "Payment processing failed: " + result.failureReason();
        return ResponseEntity.status(status)
                .body(new ApiResponse<>(succeeded, message, result, null, null));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<PaymentDetailsResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Payment retrieved.", paymentService.getPaymentById(id)));
    }

    @GetMapping("/order/{orderNumber}")
    public ResponseEntity<ApiResponse<PaymentDetailsResponse>> getByOrder(@PathVariable String orderNumber) {
        return ResponseEntity.ok(ApiResponse.ok("Payment retrieved for order.",
                paymentService.getPaymentByOrderNumber(orderNumber)));
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<PaymentDetailsResponse>>> getByCustomer(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.ok("Customer payments retrieved.",
                paymentService.getPaymentsByCustomer(customerId)));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<PaymentDetailsResponse>>> listAll() {
        return ResponseEntity.ok(ApiResponse.ok("All payment transactions retrieved.", paymentService.listAllPayments()));
    }

    @PostMapping("/{id}/refund")
    public ResponseEntity<ApiResponse<PaymentDetailsResponse>> refund(
            @PathVariable Long id,
            @Valid @RequestBody RefundRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Payment refunded successfully.",
                paymentService.refundPayment(id, request.reason())));
    }
}
