package com.b2c.flash_sale_b2c_UTC2.order.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderExpiredDetailResponse {
    private List<String> orderCodes;
    private int cartItemCount;
    private String cartItemSummary;
    private List<String> restoredBenefits;
    private Instant expiredAt;
    private int holdDurationMinutes;
}
