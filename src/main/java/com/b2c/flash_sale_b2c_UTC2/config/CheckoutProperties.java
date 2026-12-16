package com.b2c.flash_sale_b2c_UTC2.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

/**
 * Cấu hình phí khi checkout giỏ hàng (dùng chung cho Cart và Order để số FE hiển thị == số BE thu).
 */
@Configuration
@ConfigurationProperties(prefix = "app.checkout")
@Getter
@Setter
public class CheckoutProperties {

    /** Phí vận chuyển cố định cho mỗi đơn shop (VND). */
    private BigDecimal shippingFeePerOrder = new BigDecimal("30000");

    /** Subtotal đơn shop (trước voucher) từ mức này trở lên được miễn phí ship. 0 = luôn miễn phí. */
    private BigDecimal freeShippingThreshold = new BigDecimal("300000");

    /** Phí gói bảo hành VibeCare cho mỗi đơn shop (VND). 0 = chưa hỗ trợ VibeCare. */
    private BigDecimal vibeCareFeePerOrder = new BigDecimal("15000");

    /** Phí ship của một đơn shop dựa trên subtotal (giá gốc × số lượng, trước mọi voucher). */
    public BigDecimal shippingFeeFor(BigDecimal storeSubtotal) {
        if (shippingFeePerOrder == null || shippingFeePerOrder.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        if (freeShippingThreshold != null && storeSubtotal != null
                && storeSubtotal.compareTo(freeShippingThreshold) >= 0) {
            return BigDecimal.ZERO;
        }
        return shippingFeePerOrder;
    }

    /** Phí VibeCare mỗi đơn khi người mua chọn; 0 nếu tính năng tắt. */
    public BigDecimal vibeCareFee() {
        return vibeCareFeePerOrder == null || vibeCareFeePerOrder.signum() < 0 ? BigDecimal.ZERO : vibeCareFeePerOrder;
    }
}
