package com.cravedash.restaurant.client;

import com.cravedash.common.contract.InterServiceContracts.PaymentProcessRequest;
import com.cravedash.common.contract.InterServiceContracts.PaymentProcessResponse;
import com.cravedash.common.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "PAYMENT-SERVICE", path = "/api/payments")
public interface PaymentServiceClient {

    @PostMapping("/process")
    ApiResponse<PaymentProcessResponse> processPayment(@RequestBody PaymentProcessRequest request);
}
