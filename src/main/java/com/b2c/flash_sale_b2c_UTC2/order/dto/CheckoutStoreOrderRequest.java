package com.b2c.flash_sale_b2c_UTC2.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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
public class CheckoutStoreOrderRequest {

    @NotNull(message = "ID gian hàng không được để trống")
    private Long storeId;

    @NotEmpty(message = "Danh sách sản phẩm trong đơn hàng gian hàng không được để trống")
    @Valid
    private List<CheckoutItemRequest> items;

    /** Voucher của gian hàng (store_id = storeId). Voucher sàn gửi qua CreateOrderRequest.platformVoucherCode. */
    private String voucherCode;

    /** Ghi chú của người mua gửi cho gian hàng, optional. */
    @Size(max = 500, message = "Ghi chú cho gian hàng tối đa 500 ký tự")
    private String buyerNote;

    /** Mua kèm gói bảo hành VibeCare cho đơn này (phí do BE cấu hình), mặc định false. */
    private Boolean vibeCare;
}
