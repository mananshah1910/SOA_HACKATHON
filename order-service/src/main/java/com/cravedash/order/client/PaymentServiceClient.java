package com.cravedash.order.client;

import com.cravedash.common.contract.InterServiceContracts.RefundRequest;
import com.cravedash.common.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

@FeignClient(name = "PAYMENT-SERVICE", path = "/api/payments")
public interface PaymentServiceClient {

    @PostMapping("/{id}/refund")
    ApiResponse<Map<String, Object>> refundPayment(
            @PathVariable("id") Long paymentId,
            @RequestBody RefundRequest request);
}
