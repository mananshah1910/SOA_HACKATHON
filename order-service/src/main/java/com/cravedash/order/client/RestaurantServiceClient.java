package com.cravedash.order.client;

import com.cravedash.common.contract.InterServiceContracts.RestaurantFulfillmentRequest;
import com.cravedash.common.contract.InterServiceContracts.RestaurantFulfillmentResponse;
import com.cravedash.common.contract.InterServiceContracts.StockReleaseRequest;
import com.cravedash.common.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "RESTAURANT-SERVICE", path = "/api/restaurants")
public interface RestaurantServiceClient {

    @PostMapping("/{restaurantId}/fulfill-order")
    ApiResponse<RestaurantFulfillmentResponse> fulfillOrder(
            @PathVariable("restaurantId") Long restaurantId,
            @RequestBody RestaurantFulfillmentRequest request);

    @PostMapping("/{restaurantId}/menu/release-stock")
    ApiResponse<Void> releaseStock(
            @PathVariable("restaurantId") Long restaurantId,
            @RequestBody StockReleaseRequest request);
}
