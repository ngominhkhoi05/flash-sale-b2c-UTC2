package com.b2c.flash_sale_b2c_UTC2.review.controller;

import com.b2c.flash_sale_b2c_UTC2.auth.security.CustomUserDetails;
import com.b2c.flash_sale_b2c_UTC2.common.api.ApiResponse;
import com.b2c.flash_sale_b2c_UTC2.review.dto.CreateOrderReviewRequest;
import com.b2c.flash_sale_b2c_UTC2.review.dto.SubmitOrderReviewResponse;
import com.b2c.flash_sale_b2c_UTC2.review.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Tag(name = "Review - Buyer API", description = "Khách hàng gửi đánh giá cho đơn hàng đã hoàn thành")
public class OrderReviewController {

    private final ReviewService reviewService;

    @Operation(summary = "Gửi đánh giá đơn hàng", description = "Khách hàng đánh giá sản phẩm trong đơn hàng đã hoàn thành (COMPLETED)")
    @PostMapping("/{id}/reviews")
    public ResponseEntity<ApiResponse<SubmitOrderReviewResponse>> createOrderReview(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable("id") Long orderId,
            @Valid @RequestBody CreateOrderReviewRequest request
    ) {
        SubmitOrderReviewResponse response = reviewService.createOrderReview(userDetails.getUser().getId(), orderId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đánh giá đơn hàng thành công", response));
    }
}
