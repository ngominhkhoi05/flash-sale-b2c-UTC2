package com.b2c.flash_sale_b2c_UTC2.order.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderFailedDetailResponse {
    private List<String> orderCodes;
    private String transactionId;
    private BigDecimal grandTotal;
    private Instant heldUntil;
    private String rejectionReason;
    private AddressDto address;
    private String paymentMethod;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AddressDto {
        private String recipientName;
        private String recipientPhone;
        private String addressText;
    }
}
