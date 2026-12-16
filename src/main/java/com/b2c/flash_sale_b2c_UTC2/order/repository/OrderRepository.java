package com.b2c.flash_sale_b2c_UTC2.order.repository;

import com.b2c.flash_sale_b2c_UTC2.order.entity.Order;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByOrderCode(String orderCode);

    /**
     * Các đơn còn hiệu lực (chưa huỷ) trong cùng nhóm checkout, cùng voucher sàn, trừ đơn đang xét.
     * Dùng để chuyển "neo" lượt dùng voucher sàn khi đơn neo bị huỷ.
     */
    @Query("SELECT o FROM Order o WHERE o.checkoutCode = :checkoutCode AND o.id <> :excludeOrderId "
            + "AND o.platformVoucher.id = :voucherId "
            + "AND o.status NOT IN ('CANCELLED', 'CANCELLED_USER', 'CANCELLED_TIMEOUT') ORDER BY o.id ASC")
    List<Order> findActiveCheckoutSiblingsWithPlatformVoucher(@Param("checkoutCode") String checkoutCode,
                                                              @Param("voucherId") Long voucherId,
                                                              @Param("excludeOrderId") Long excludeOrderId);
    Page<Order> findByBuyerId(Long buyerId, Pageable pageable);
    Page<Order> findByBuyerIdAndStatus(Long buyerId, String status, Pageable pageable);
    Page<Order> findByStoreId(Long storeId, Pageable pageable);
    Page<Order> findByStoreIdAndStatus(Long storeId, String status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2")})
    @Query("SELECT o FROM Order o WHERE o.status = 'PENDING_PAYMENT' AND o.expiresAt < :now AND o.slot IS NOT NULL")
    List<Order> findExpiredPendingOrdersWithLock(@Param("now") Instant now, Pageable pageable);

    @Query("SELECT o FROM Order o WHERE o.status = 'PENDING_PAYMENT' AND o.expiresAt < :now AND o.slot IS NOT NULL")
    List<Order> findExpiredPendingOrders(@Param("now") Instant now, Pageable pageable);

    @Modifying
    @Query("UPDATE Order o SET o.status = 'CANCELLED_TIMEOUT', o.updatedAt = :now WHERE o.id = :orderId AND o.status = 'PENDING_PAYMENT'")
    int cancelTimeoutIfPending(@Param("orderId") Long orderId, @Param("now") Instant now);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.slot.id = :slotId AND o.status = 'PENDING_PAYMENT'")
    long countPendingBySlotId(@Param("slotId") Long slotId);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.slot.id = :slotId AND o.status NOT IN ('PENDING_PAYMENT', 'CANCELLED', 'CANCELLED_TIMEOUT')")
    long countSuccessfulOrdersBySlotId(@Param("slotId") Long slotId);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.slot.id = :slotId AND o.status NOT IN ('PENDING_PAYMENT', 'CANCELLED', 'CANCELLED_TIMEOUT')")
    BigDecimal sumTotalRevenueBySlotId(@Param("slotId") Long slotId);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.slot.id = :slotId AND o.status = 'CANCELLED_TIMEOUT'")
    long countExpiredOrdersBySlotId(@Param("slotId") Long slotId);

    /**
     * Count orders by store ID and status.
     */
    long countByStoreIdAndStatus(Long storeId, String status);

    /**
     * Count orders by store ID created within a time range.
     */
    @Query("SELECT COUNT(o) FROM Order o WHERE o.store.id = :storeId AND o.createdAt >= :start AND o.createdAt < :end")
    long countByStoreIdAndCreatedAtBetween(
            @Param("storeId") Long storeId,
            @Param("start") Instant start,
            @Param("end") Instant end);

    /**
     * Sum total amount of orders by store ID created within a time range and with given statuses.
     */
    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.store.id = :storeId AND o.createdAt >= :start AND o.createdAt < :end AND o.status IN :statuses")
    BigDecimal sumTotalAmountByStoreIdAndCreatedAtBetweenAndStatusIn(
            @Param("storeId") Long storeId,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") List<String> statuses);

    @Query("SELECT o.store.id, count(o) FROM Order o WHERE o.store.id IN :storeIds GROUP BY o.store.id")
    List<Object[]> countOrdersByStoreIds(@Param("storeIds") List<Long> storeIds);

    /**
     * Count orders grouped by buyerId (for admin user list sidebar summary).
     * Returns rows of {@code [buyerId(Long), orderCount(Long)]} — buyers with zero orders are
     * NOT included; caller must default missing keys to 0.
     *
     * <p>Used by {@code UserServiceImpl.listAdminUsers} to batch-load order counts for many
     * users at once, avoiding N+1.
     */
    @Query("SELECT o.buyer.id, count(o) FROM Order o WHERE o.buyer.id IN :buyerIds GROUP BY o.buyer.id")
    List<Object[]> countOrdersByBuyerIds(@Param("buyerIds") List<Long> buyerIds);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.createdAt >= :start AND o.createdAt < :end AND o.status IN :statuses")
    long countByCreatedAtBetweenAndStatusIn(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") List<String> statuses);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.createdAt >= :start AND o.createdAt < :end AND o.status IN :statuses")
    BigDecimal sumTotalAmountByCreatedAtBetweenAndStatusIn(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") List<String> statuses);

    @Query("SELECT o FROM Order o WHERE o.createdAt >= :start AND o.createdAt < :end AND o.status IN :statuses ORDER BY o.createdAt ASC")
    List<Order> findOrdersForDashboard(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") List<String> statuses);

    @Query("""
        SELECT s.id, s.storeName, u.fullName, COALESCE(SUM(o.totalAmount), 0), COUNT(o)
        FROM Order o
        JOIN o.store s
        JOIN s.user u
        WHERE o.createdAt >= :start AND o.createdAt < :end AND o.status IN :statuses
        GROUP BY s.id, s.storeName, u.fullName
        ORDER BY SUM(o.totalAmount) DESC
    """)
    List<Object[]> findTopStoresByRevenue(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") List<String> statuses,
            Pageable pageable);

    @Query("""
        SELECT c.id, c.name, COALESCE(SUM(oi.priceAtPurchase * oi.quantity), 0)
        FROM OrderItem oi
        JOIN oi.order o
        JOIN oi.variant v
        JOIN v.product p
        JOIN p.category c
        WHERE o.createdAt >= :start AND o.createdAt < :end AND o.status IN :statuses
        GROUP BY c.id, c.name
        ORDER BY SUM(oi.priceAtPurchase * oi.quantity) DESC
    """)
    List<Object[]> findCategoryRevenueBreakdown(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("statuses") List<String> statuses);
}
