package com.b2c.flash_sale_b2c_UTC2.voucher.entity;

import com.b2c.flash_sale_b2c_UTC2.order.entity.Order;
import com.b2c.flash_sale_b2c_UTC2.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Entity đại diện cho bảng voucher_usages (Lịch sử sử dụng Voucher).
 */
@Entity
@Table(name = "voucher_usages",
        uniqueConstraints = @UniqueConstraint(name = "uk_voucher_usages_order_voucher", columnNames = {"order_id", "voucher_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoucherUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voucher_id", nullable = false)
    private Voucher voucher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * Đơn hàng gắn với lượt dùng. Một đơn có thể có tối đa 1 voucher shop + 1 voucher sàn
     * (UNIQUE(order_id, voucher_id)). Voucher sàn chỉ ghi 1 bản ghi cho cả lần checkout,
     * gắn vào 1 đơn "neo" trong nhóm checkout.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "discount_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "used_at")
    private Instant usedAt;
}
