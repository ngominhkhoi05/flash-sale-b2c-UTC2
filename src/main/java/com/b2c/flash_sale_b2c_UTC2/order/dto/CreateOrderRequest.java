package com.b2c.flash_sale_b2c_UTC2.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateOrderRequest {

    @NotNull(message = "ID địa chỉ giao hàng không được để trống")
    private Long shippingAddressId;

    @NotEmpty(message = "Danh sách đơn hàng tách theo gian hàng không được để trống")
    @Valid
    private List<CheckoutStoreOrderRequest> storeOrders;

    @NotBlank(message = "Phương thức thanh toán không được để trống")
    @Pattern(regexp = "(?i)ZALOPAY|COD", message = "Phương thức thanh toán chỉ hỗ trợ ZALOPAY hoặc COD")
    private String paymentMethod;

    /**
     * Voucher sàn (store_id NULL) áp cho cả lần checkout, optional.
     * Mức giảm tính trên Σ (subtotal − giảm voucher shop) và phân bổ theo tỉ lệ vào từng đơn shop.
     */
    @Size(max = 50, message = "Mã voucher sàn tối đa 50 ký tự")
    private String platformVoucherCode;
}
