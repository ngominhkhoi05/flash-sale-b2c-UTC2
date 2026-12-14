package com.b2c.flash_sale_b2c_UTC2.order.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePaymentMethodRequest {
    @NotBlank(message = "Phương thức thanh toán không được để trống")
    private String paymentMethod;
}
