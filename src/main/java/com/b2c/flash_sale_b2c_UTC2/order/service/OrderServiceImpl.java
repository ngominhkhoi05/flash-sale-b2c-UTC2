package com.b2c.flash_sale_b2c_UTC2.order.service;

import com.b2c.flash_sale_b2c_UTC2.cart.entity.Cart;
import com.b2c.flash_sale_b2c_UTC2.cart.repository.CartItemRepository;
import com.b2c.flash_sale_b2c_UTC2.cart.repository.CartRepository;
import com.b2c.flash_sale_b2c_UTC2.common.api.PageResponse;
import com.b2c.flash_sale_b2c_UTC2.common.exception.BusinessException;
import com.b2c.flash_sale_b2c_UTC2.config.CheckoutProperties;
import com.b2c.flash_sale_b2c_UTC2.flashsale.realtime.FlashSaleWsBroadcaster;
import com.b2c.flash_sale_b2c_UTC2.image.enums.ImageOwnerType;
import com.b2c.flash_sale_b2c_UTC2.image.service.ImageService;
import com.b2c.flash_sale_b2c_UTC2.order.dto.CheckoutItemRequest;
import com.b2c.flash_sale_b2c_UTC2.order.dto.CheckoutStoreOrderRequest;
import com.b2c.flash_sale_b2c_UTC2.order.dto.CreateOrderRequest;
import com.b2c.flash_sale_b2c_UTC2.order.dto.OrderItemResponse;
import com.b2c.flash_sale_b2c_UTC2.order.dto.OrderResponse;
import com.b2c.flash_sale_b2c_UTC2.order.dto.QrOrderDetailResponse;
import com.b2c.flash_sale_b2c_UTC2.order.dto.QrShopOrderResponse;
import com.b2c.flash_sale_b2c_UTC2.order.dto.UpdateOrderStatusRequest;
import com.b2c.flash_sale_b2c_UTC2.order.entity.Order;
import com.b2c.flash_sale_b2c_UTC2.order.entity.OrderItem;
import com.b2c.flash_sale_b2c_UTC2.order.exception.OrderErrorCode;
import com.b2c.flash_sale_b2c_UTC2.payment.entity.Payment;
import com.b2c.flash_sale_b2c_UTC2.store.enums.StoreTier;
import com.b2c.flash_sale_b2c_UTC2.order.mapper.OrderMapper;
import com.b2c.flash_sale_b2c_UTC2.order.repository.OrderItemRepository;
import com.b2c.flash_sale_b2c_UTC2.order.repository.OrderRepository;
import com.b2c.flash_sale_b2c_UTC2.product.entity.ProductVariant;
import com.b2c.flash_sale_b2c_UTC2.product.repository.ProductRepository;
import com.b2c.flash_sale_b2c_UTC2.product.repository.ProductVariantRepository;
import com.b2c.flash_sale_b2c_UTC2.store.entity.Store;
import com.b2c.flash_sale_b2c_UTC2.store.exception.StoreErrorCode;
import com.b2c.flash_sale_b2c_UTC2.store.repository.StoreRepository;
import com.b2c.flash_sale_b2c_UTC2.user.entity.Address;
import com.b2c.flash_sale_b2c_UTC2.user.entity.User;
import com.b2c.flash_sale_b2c_UTC2.user.exception.UserErrorCode;
import com.b2c.flash_sale_b2c_UTC2.user.repository.AddressRepository;
import com.b2c.flash_sale_b2c_UTC2.user.repository.UserRepository;
import com.b2c.flash_sale_b2c_UTC2.voucher.entity.Voucher;
import com.b2c.flash_sale_b2c_UTC2.voucher.entity.VoucherUsage;
import com.b2c.flash_sale_b2c_UTC2.voucher.exception.VoucherErrorCode;
import com.b2c.flash_sale_b2c_UTC2.voucher.repository.VoucherRepository;
import com.b2c.flash_sale_b2c_UTC2.voucher.repository.VoucherUsageRepository;
import com.b2c.flash_sale_b2c_UTC2.voucher.service.VoucherService;
import com.b2c.flash_sale_b2c_UTC2.payment.dto.PaymentResponse;
import com.b2c.flash_sale_b2c_UTC2.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final AddressRepository addressRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository voucherUsageRepository;
    private final VoucherService voucherService;
        private final CartRepository cartRepository;
    private final com.b2c.flash_sale_b2c_UTC2.payment.repository.PaymentRepository paymentRepository;
    private final PaymentService paymentService;
    private final CartItemRepository cartItemRepository;
    private final ImageService imageService;
    private final OrderMapper orderMapper;
    private final CheckoutProperties checkoutProperties;

    // WebSocket broadcaster — optional, gracefully no-op if null (e.g. in tests)
    private final FlashSaleWsBroadcaster wsBroadcaster;

    @Override
    @Transactional
    public List<OrderResponse> createOrders(Long buyerId, CreateOrderRequest request) {
        String paymentMethod = normalizePaymentMethod(request.getPaymentMethod());

        User buyer = userRepository.findById(buyerId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        // 1. Ownership check địa chỉ giao hàng của Buyer
        Address address = addressRepository.findById(request.getShippingAddressId())
                .orElseThrow(() -> new BusinessException(UserErrorCode.ADDRESS_NOT_FOUND));

        if (address.getUser() == null || !address.getUser().getId().equals(buyerId)) {
            throw new BusinessException(UserErrorCode.ADDRESS_ACCESS_DENIED);
        }

        String recipientName = address.getContactName();
        String recipientPhone = address.getPhone();
        String shippingAddressText = String.format("%s, %s, %s, %s",
                address.getDetailAddress(), address.getWard(), address.getDistrict(), address.getProvince());

        Cart buyerCart = cartRepository.findByUserId(buyerId).orElse(null);
        String checkoutCode = "CHK-" + System.currentTimeMillis() + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // 2. Tách đơn theo từng Gian hàng (Order Splitting): trừ kho, snapshot item, áp voucher shop
        List<StoreOrderDraft> drafts = new ArrayList<>();
        for (CheckoutStoreOrderRequest storeRequest : request.getStoreOrders()) {
            drafts.add(buildStoreOrderDraft(buyerId, storeRequest, buyerCart));
        }

        // 3. Voucher sàn: tính trên Σ base_i, phân bổ theo tỉ lệ base_i, +1 lượt dùng cho cả lần checkout
        Voucher platformVoucher = null;
        List<BigDecimal> platformShares = drafts.stream().map(d -> BigDecimal.ZERO).toList();
        BigDecimal platformDiscount = BigDecimal.ZERO;

        if (request.getPlatformVoucherCode() != null && !request.getPlatformVoucherCode().isBlank()) {
            List<BigDecimal> bases = drafts.stream().map(StoreOrderDraft::baseAmount).toList();
            BigDecimal checkoutBase = bases.stream().reduce(BigDecimal.ZERO, BigDecimal::add);

            Voucher voucher = voucherService.validatePlatformVoucherForCheckout(
                    request.getPlatformVoucherCode(), buyerId, checkoutBase);
            platformDiscount = voucherService.calculateDiscountAmount(voucher, checkoutBase);

            if (platformDiscount.signum() > 0) {
                platformVoucher = voucher;
                platformShares = allocateProportionally(platformDiscount, bases);
                platformVoucher.setUsedQuantity(platformVoucher.getUsedQuantity() + 1);
                voucherRepository.save(platformVoucher);
            }
        }

        // 4. Lưu từng đơn shop
        List<Order> savedOrders = new ArrayList<>();
        List<List<OrderItem>> savedItems = new ArrayList<>();
        boolean isCod = "COD".equals(paymentMethod);
        Instant now = Instant.now();

        for (int i = 0; i < drafts.size(); i++) {
            StoreOrderDraft draft = drafts.get(i);
            Store store = draft.store();
            BigDecimal platformShare = platformShares.get(i);

            BigDecimal shippingFee = checkoutProperties.shippingFeeFor(draft.subtotalAmount());
            BigDecimal vibeCareFee = Boolean.TRUE.equals(draft.request().getVibeCare())
                    ? checkoutProperties.vibeCareFee() : BigDecimal.ZERO;

            BigDecimal goodsAmount = draft.baseAmount().subtract(platformShare).max(BigDecimal.ZERO);
            BigDecimal totalAmount = goodsAmount.add(shippingFee).add(vibeCareFee);

            BigDecimal commissionRate = store.getDefaultCommissionRate() != null ?
                    store.getDefaultCommissionRate() : new BigDecimal("0.0500");

            // Sàn chịu voucher sàn + thu VibeCare; shop nhận (base − hoa hồng) + phí ship
            BigDecimal commission = draft.baseAmount().multiply(commissionRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal sellerAmount = draft.baseAmount().subtract(commission).add(shippingFee);
            BigDecimal platformFee = totalAmount.subtract(sellerAmount);

            String orderCode = "ORD-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

            Order order = Order.builder()
                    .orderCode(orderCode)
                    .checkoutCode(checkoutCode)
                    .buyer(buyer)
                    .store(store)
                    .voucher(draft.shopVoucher())
                    .platformVoucher(platformVoucher)
                    .shippingAddress(address)
                    .recipientName(recipientName)
                    .recipientPhone(recipientPhone)
                    .shippingAddressText(shippingAddressText)
                    .subtotalAmount(draft.subtotalAmount())
                    .voucherDiscountAmount(draft.shopDiscountAmount())
                    .platformVoucherDiscountAmount(platformShare)
                    .shippingFee(shippingFee)
                    .vibeCareFeeAmount(vibeCareFee)
                    .buyerNote(normalizeBuyerNote(draft.request().getBuyerNote()))
                    .totalAmount(totalAmount)
                    .commissionRate(commissionRate)
                    .platformFee(platformFee)
                    .sellerAmount(sellerAmount)
                    .status("PENDING_PAYMENT")
                    // COD không giữ chỗ có thời hạn; ZaloPay giữ chỗ 300s
                    .expiresAt(isCod ? null : now.plusSeconds(300))
                    .createdAt(now)
                    .updatedAt(now)
                    .build();

            order = orderRepository.save(order);

            for (OrderItem orderItem : draft.items()) {
                orderItem.setOrder(order);
                orderItemRepository.save(orderItem);
            }

            if (draft.shopVoucher() != null) {
                voucherUsageRepository.save(VoucherUsage.builder()
                        .voucher(draft.shopVoucher())
                        .user(buyer)
                        .order(order)
                        .discountAmount(draft.shopDiscountAmount())
                        .usedAt(now)
                        .build());
            }

            savedOrders.add(order);
            savedItems.add(draft.items());
        }

        // Voucher sàn: 1 bản ghi usage cho cả lần checkout, neo vào đơn đầu tiên của nhóm
        if (platformVoucher != null && !savedOrders.isEmpty()) {
            voucherUsageRepository.save(VoucherUsage.builder()
                    .voucher(platformVoucher)
                    .user(buyer)
                    .order(savedOrders.get(0))
                    .discountAmount(platformDiscount)
                    .usedAt(now)
                    .build());
        }

        // 5. Thanh toán: COD xác nhận ngay trong cùng transaction (tránh đơn A CONFIRMED, đơn B timeout)
        List<OrderResponse> createdOrders = new ArrayList<>();
        for (int i = 0; i < savedOrders.size(); i++) {
            Order order = savedOrders.get(i);

            PaymentResponse paymentResp = null;
            if (isCod) {
                paymentResp = paymentService.confirmCodPayment(buyerId, order.getId());
                order.setStatus("CONFIRMED");
            } else {
                try {
                    paymentResp = paymentService.createZaloPayPayment(buyerId, order.getId());
                } catch (Exception e) {
                    log.warn("Auto-create ZaloPay payment failed during createOrders for orderId={}: {}",
                            order.getId(), e.getMessage());
                }
            }

            OrderResponse response = orderMapper.toResponse(order);
            response.setItems(enrichItemResponses(savedItems.get(i)));
            response.setPaymentMethod(paymentMethod);
            response.setPaymentStatus(paymentResp != null && paymentResp.getStatus() != null
                    ? paymentResp.getStatus() : "PENDING");
            if (paymentResp != null) {
                response.setPaymentUrl(paymentResp.getPaymentUrl());
                response.setQrCodeUrl(paymentResp.getQrCodeUrl());
            }

            createdOrders.add(response);
            log.info("Tạo thành công đơn hàng orderCode={} (checkoutCode={}) cho storeId={}, paymentMethod={}",
                    order.getOrderCode(), checkoutCode, order.getStore().getId(), paymentMethod);

            if (wsBroadcaster != null) {
                wsBroadcaster.broadcastNewOrderToStore(order.getStore().getId(), response);
            }
        }

        return createdOrders;
    }

    /** Dữ liệu trung gian của một đơn shop trước khi lưu (đã trừ kho, đã áp voucher shop). */
    private record StoreOrderDraft(
            CheckoutStoreOrderRequest request,
            Store store,
            List<OrderItem> items,
            BigDecimal subtotalAmount,
            Voucher shopVoucher,
            BigDecimal shopDiscountAmount) {

        /** base_i = subtotal_i − giảm voucher shop_i. */
        BigDecimal baseAmount() {
            return subtotalAmount.subtract(shopDiscountAmount).max(BigDecimal.ZERO);
        }
    }

    private StoreOrderDraft buildStoreOrderDraft(Long buyerId, CheckoutStoreOrderRequest storeRequest, Cart buyerCart) {
        Store store = storeRepository.findById(storeRequest.getStoreId())
                .orElseThrow(() -> new BusinessException(StoreErrorCode.STORE_NOT_FOUND));

        if (!"APPROVED".equalsIgnoreCase(store.getStatus())) {
            throw new BusinessException(OrderErrorCode.STORE_NOT_APPROVED);
        }

        if (storeRequest.getItems() == null || storeRequest.getItems().isEmpty()) {
            throw new BusinessException(OrderErrorCode.EMPTY_ORDER_ITEMS);
        }

        BigDecimal subtotalAmount = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();

        // Deduct base stock & create OrderItems snapshots
        for (CheckoutItemRequest itemReq : storeRequest.getItems()) {
            ProductVariant variant = productVariantRepository.findById(itemReq.getVariantId())
                    .orElseThrow(() -> new BusinessException(OrderErrorCode.INSUFFICIENT_VARIANT_STOCK));

            if (variant.getStockQuantity() < itemReq.getQuantity()) {
                throw new BusinessException(OrderErrorCode.INSUFFICIENT_VARIANT_STOCK);
            }

            // Trừ tồn kho gốc
            variant.setStockQuantity(variant.getStockQuantity() - itemReq.getQuantity());
            productVariantRepository.save(variant);

            BigDecimal price = variant.getOriginalPrice();
            subtotalAmount = subtotalAmount.add(price.multiply(BigDecimal.valueOf(itemReq.getQuantity())));

            orderItems.add(OrderItem.builder()
                    .variant(variant)
                    .productName(variant.getProduct().getName())
                    .variantName(variant.getVariantName())
                    .priceAtPurchase(price)
                    .quantity(itemReq.getQuantity())
                    .build());

            // Clear from buyer's cart
            if (buyerCart != null) {
                cartItemRepository.findByCartIdAndVariantId(buyerCart.getId(), variant.getId())
                        .ifPresent(cartItemRepository::delete);
            }
        }

        // Apply voucher shop nếu có
        Voucher voucher = null;
        BigDecimal voucherDiscountAmount = BigDecimal.ZERO;

        if (storeRequest.getVoucherCode() != null && !storeRequest.getVoucherCode().isBlank()) {
            voucher = voucherService.validateVoucherForOrder(
                    storeRequest.getVoucherCode(), buyerId, store.getId(), subtotalAmount);
            if (voucher.getStore() == null) {
                // Voucher sàn phải đi qua platformVoucherCode (tránh +N lượt dùng khi gửi cho nhiều shop)
                throw new BusinessException(VoucherErrorCode.VOUCHER_NOT_STORE);
            }
            voucherDiscountAmount = voucherService.calculateDiscountAmount(voucher, subtotalAmount);

            voucher.setUsedQuantity(voucher.getUsedQuantity() + 1);
            voucherRepository.save(voucher);
        }

        return new StoreOrderDraft(storeRequest, store, orderItems, subtotalAmount, voucher, voucherDiscountAmount);
    }

    /**
     * Phân bổ {@code total} theo tỉ lệ {@code weights}, làm tròn xuống đến đồng; phần dư dồn vào phần tử cuối
     * để Σ kết quả == total.
     */
    static List<BigDecimal> allocateProportionally(BigDecimal total, List<BigDecimal> weights) {
        List<BigDecimal> result = new ArrayList<>(weights.size());
        BigDecimal sumWeights = weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (weights.isEmpty() || total == null || total.signum() <= 0 || sumWeights.signum() <= 0) {
            weights.forEach(w -> result.add(BigDecimal.ZERO));
            return result;
        }

        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < weights.size() - 1; i++) {
            BigDecimal share = total.multiply(weights.get(i)).divide(sumWeights, 0, RoundingMode.DOWN);
            result.add(share);
            allocated = allocated.add(share);
        }
        result.add(total.subtract(allocated));
        return result;
    }

    private String normalizePaymentMethod(String paymentMethod) {
        String method = paymentMethod == null ? "" : paymentMethod.trim().toUpperCase();
        if (!"ZALOPAY".equals(method) && !"COD".equals(method)) {
            throw new BusinessException(OrderErrorCode.INVALID_PAYMENT_METHOD);
        }
        return method;
    }

    private String normalizeBuyerNote(String buyerNote) {
        if (buyerNote == null || buyerNote.isBlank()) {
            return null;
        }
        return buyerNote.trim();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getBuyerOrders(Long buyerId, Pageable pageable) {
        Page<Order> page = orderRepository.findByBuyerId(buyerId, pageable);
        List<OrderResponse> content = page.getContent().stream().map(this::enrichOrderResponse).toList();
        return PageResponse.of(page, content);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getBuyerOrderDetail(Long buyerId, Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

        if (!order.getBuyer().getId().equals(buyerId)) {
            throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
        }

        return enrichOrderResponse(order);
    }

    @Override
    @Transactional
    public OrderResponse cancelOrder(Long buyerId, Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

        if (!order.getBuyer().getId().equals(buyerId)) {
            throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
        }

        if (!"PENDING_PAYMENT".equalsIgnoreCase(order.getStatus()) && !"CREATED".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(OrderErrorCode.INVALID_STATUS_TRANSITION);
        }

        // Refund base stock to variant
        List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
        for (OrderItem item : items) {
            ProductVariant variant = item.getVariant();
            variant.setStockQuantity(variant.getStockQuantity() + item.getQuantity());
            productVariantRepository.save(variant);
        }

        // Bồi hoàn lượt dùng voucher nếu có áp dụng
        voucherService.rollbackVoucherUsage(order.getId());

        order.setStatus("CANCELLED");
        order.setUpdatedAt(Instant.now());
        order = orderRepository.save(order);

        log.info("Khách hàng buyerId={} đã hủy đơn hàng id={}", buyerId, orderId);
        return enrichOrderResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getSellerOrders(Long sellerUserId, Pageable pageable) {
        return getSellerOrders(sellerUserId, null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> getSellerOrders(Long sellerUserId, String status, Pageable pageable) {
        Store store = storeRepository.findByUserId(sellerUserId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.STORE_NOT_FOUND));

        Page<Order> page;
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim())) {
            page = orderRepository.findByStoreIdAndStatus(store.getId(), status.trim().toUpperCase(), pageable);
        } else {
            page = orderRepository.findByStoreId(store.getId(), pageable);
        }

        List<OrderResponse> content = page.getContent().stream().map(this::enrichOrderResponse).toList();
        return PageResponse.of(page, content);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getSellerOrderDetail(Long sellerUserId, Long orderId) {
        Store store = storeRepository.findByUserId(sellerUserId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.STORE_NOT_FOUND));

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

        if (!order.getStore().getId().equals(store.getId())) {
            throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
        }

        return enrichOrderResponse(order);
    }

    @Override
    @Transactional
    public OrderResponse updateOrderStatusBySeller(Long sellerUserId, Long orderId, UpdateOrderStatusRequest request) {
        Store store = storeRepository.findByUserId(sellerUserId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.STORE_NOT_FOUND));

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));

        if (!order.getStore().getId().equals(store.getId())) {
            throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
        }

        String newStatus = request.getStatus().trim().toUpperCase();
        if ("CANCELLED".equals(newStatus) && !"CANCELLED".equals(order.getStatus())) {
            // Restore stock if seller cancels order
            List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
            for (OrderItem item : items) {
                ProductVariant variant = item.getVariant();
                variant.setStockQuantity(variant.getStockQuantity() + item.getQuantity());
                productVariantRepository.save(variant);
            }

            // Bồi hoàn lượt dùng voucher nếu có áp dụng
            voucherService.rollbackVoucherUsage(order.getId());
        }

        // When order transitions to COMPLETED, increment product.total_sold
        if ("COMPLETED".equals(newStatus) && !"COMPLETED".equals(order.getStatus())) {
            List<OrderItem> completedItems = orderItemRepository.findByOrderId(order.getId());
            for (OrderItem item : completedItems) {
                productRepository.incrementTotalSold(item.getVariant().getProduct().getId(), item.getQuantity());
            }
            log.info("Order id={} COMPLETED: incremented totalSold for {} products", orderId, completedItems.size());
        }

        order.setStatus(newStatus);
        order.setUpdatedAt(Instant.now());
        order = orderRepository.save(order);

        log.info("Seller storeId={} cập nhật trạng thái đơn hàng id={} thành {}", store.getId(), orderId, newStatus);

        // Push trạng thái đơn mới tới buyer qua WebSocket
        if (wsBroadcaster != null) {
            try {
                String buyerUsername = order.getBuyer().getEmail();
                wsBroadcaster.sendOrderStatusUpdateToUser(buyerUsername, order.getOrderCode(),
                        order.getId(), newStatus);
            } catch (Exception e) {
                log.warn("[WS] Failed to send ORDER_STATUS_CHANGED for orderId={}: {}", orderId, e.getMessage());
            }
        }

        OrderResponse enriched = enrichOrderResponse(order);
        if (wsBroadcaster != null) {
            try {
                wsBroadcaster.broadcastNewOrderToStore(store.getId(), enriched);
            } catch (Exception e) {
                log.warn("[WS] Failed to broadcast order update to store {}: {}", store.getId(), e.getMessage());
            }
        }

        return enriched;
    }

    private OrderResponse enrichOrderResponse(Order order) {
        OrderResponse response = orderMapper.toResponse(order);
        List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
        response.setItems(enrichItemResponses(items));

        // Enrich payment info from payments table
        List<com.b2c.flash_sale_b2c_UTC2.payment.entity.Payment> payments =
                paymentRepository.findByOrderId(order.getId());
        if (payments != null && !payments.isEmpty()) {
            com.b2c.flash_sale_b2c_UTC2.payment.entity.Payment latest = payments.get(payments.size() - 1);
            response.setPaymentMethod(latest.getPaymentMethod());
            response.setPaymentStatus(latest.getStatus());
            response.setPaymentUrl(latest.getPaymentUrl());
            response.setQrCodeUrl(latest.getQrCodeData());
        }

        // Build timeline from order status history
        List<com.b2c.flash_sale_b2c_UTC2.order.dto.OrderTimelineDto> timeline = new java.util.ArrayList<>();
        timeline.add(com.b2c.flash_sale_b2c_UTC2.order.dto.OrderTimelineDto.builder()
                .status("PENDING_PAYMENT").label("Chờ thanh toán").at(order.getCreatedAt()).build());
        if (order.getShippedAt() != null) {
            timeline.add(com.b2c.flash_sale_b2c_UTC2.order.dto.OrderTimelineDto.builder()
                    .status("SHIPPING").label("Đang giao hàng").at(order.getShippedAt()).build());
        }
        if (order.getCompletedAt() != null) {
            timeline.add(com.b2c.flash_sale_b2c_UTC2.order.dto.OrderTimelineDto.builder()
                    .status("COMPLETED").label("Hoàn thành").at(order.getCompletedAt()).build());
        }
        response.setTimeline(timeline);

        return response;
    }

    @Override
    @Transactional
    public QrOrderDetailResponse getOrderQrDetail(Long buyerId, String orderCode) {
        if (orderCode == null || orderCode.isBlank()) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }

        List<String> orderCodes = Arrays.stream(orderCode.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();

        if (orderCodes.isEmpty()) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }

        List<Order> orders = new ArrayList<>();
        for (String code : orderCodes) {
            Order order = orderRepository.findByOrderCode(code)
                    .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
            if (!order.getBuyer().getId().equals(buyerId)) {
                throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
            }
            orders.add(order);
        }

        BigDecimal totalAmount = BigDecimal.ZERO;
        Instant earliestExpiry = null;
        List<QrShopOrderResponse> shopOrders = new ArrayList<>();

        for (Order o : orders) {
            totalAmount = totalAmount.add(o.getTotalAmount());
            if (o.getExpiresAt() != null) {
                if (earliestExpiry == null || o.getExpiresAt().isBefore(earliestExpiry)) {
                    earliestExpiry = o.getExpiresAt();
                }
            }

            List<OrderItem> items = orderItemRepository.findByOrderId(o.getId());
            String itemSummary = items.stream()
                    .map(item -> item.getProductName() + " × " + item.getQuantity())
                    .collect(Collectors.joining(", "));

            String storeBadge = "";
            if (o.getStore() != null && o.getStore().getTier() != null) {
                switch (o.getStore().getTier()) {
                    case OFFICIAL_MALL -> storeBadge = "OfficialMall";
                    case PREFERRED -> storeBadge = "Mall";
                    default -> storeBadge = "";
                }
            }

            shopOrders.add(QrShopOrderResponse.builder()
                    .orderId(o.getId())
                    .storeId(o.getStore() != null ? o.getStore().getId() : null)
                    .storeName(o.getStore() != null ? o.getStore().getStoreName() : "")
                    .storeBadge(storeBadge)
                    .orderCode(o.getOrderCode())
                    .amount(o.getTotalAmount())
                    .itemSummary(itemSummary)
                    .build());
        }

        if (earliestExpiry == null) {
            earliestExpiry = orders.get(0).getCreatedAt() != null ?
                    orders.get(0).getCreatedAt().plusSeconds(900) : Instant.now().plusSeconds(900);
        }

        String qrCodeUrl = null;
        String paymentUrl = null;
        String paymentStatus = "PENDING";

        if (!orders.isEmpty()) {
            Order primaryOrder = orders.get(0);
            List<Payment> payments = paymentRepository.findByOrderId(primaryOrder.getId());
            Payment latest = (payments != null && !payments.isEmpty()) ? payments.get(payments.size() - 1) : null;
            if (latest == null && paymentService != null && "PENDING_PAYMENT".equalsIgnoreCase(primaryOrder.getStatus())) {
                try {
                    PaymentResponse createdPayment = paymentService.createZaloPayPayment(buyerId, primaryOrder.getId());
                    qrCodeUrl = createdPayment.getQrCodeUrl();
                    paymentUrl = createdPayment.getPaymentUrl();
                    paymentStatus = createdPayment.getStatus();
                } catch (Exception e) {
                    log.warn("Auto-create ZaloPay payment failed in getOrderQrDetail for orderId={}: {}",
                            primaryOrder.getId(), e.getMessage());
                }
            } else if (latest != null) {
                paymentUrl = latest.getPaymentUrl();
                paymentStatus = latest.getStatus();
                qrCodeUrl = latest.getQrCodeData();
                if ((qrCodeUrl == null || qrCodeUrl.isBlank() || qrCodeUrl.contains("vietqr"))
                        && paymentUrl != null && !paymentUrl.isBlank()) {
                    qrCodeUrl = com.b2c.flash_sale_b2c_UTC2.common.util.QrCodeGenerator.generateQrBase64(paymentUrl, 300, 300);
                    latest.setQrCodeData(qrCodeUrl);
                    paymentRepository.save(latest);
                }
            }
        }

        if (paymentUrl == null || paymentUrl.isBlank()) {
            String amountStr = totalAmount.stripTrailingZeros().toPlainString();
            String safeOrderCode = URLEncoder.encode(orderCode, StandardCharsets.UTF_8);
            paymentUrl = "https://qcgateway.zalopay.vn/openinapp?order=" + safeOrderCode + "&amount=" + amountStr;
        }

        if (qrCodeUrl == null || qrCodeUrl.isBlank() || qrCodeUrl.contains("vietqr")) {
            qrCodeUrl = com.b2c.flash_sale_b2c_UTC2.common.util.QrCodeGenerator.generateQrBase64(paymentUrl, 300, 300);
        }

        return QrOrderDetailResponse.builder()
                .orderId(orders.get(0).getId())
                .orderCode(orderCode)
                .paymentStatus(paymentStatus)
                .qrCodeUrl(qrCodeUrl)
                .expiresAt(earliestExpiry)
                .paymentExpiry(earliestExpiry)
                .amount(totalAmount)
                .totalAmount(totalAmount)
                .paymentUrl(paymentUrl)
                .shopOrders(shopOrders)
                .build();
    }

    private List<OrderItemResponse> enrichItemResponses(List<OrderItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        List<OrderItemResponse> itemResponses = orderMapper.toItemResponseList(items);
        if (itemResponses == null || itemResponses.isEmpty()) {
            return itemResponses != null ? itemResponses : List.of();
        }

        List<Long> variantIds = items.stream()
                .filter(i -> i.getVariant() != null)
                .map(i -> i.getVariant().getId())
                .distinct().toList();
        List<Long> productIds = items.stream()
                .filter(i -> i.getVariant() != null && i.getVariant().getProduct() != null)
                .map(i -> i.getVariant().getProduct().getId())
                .distinct().toList();

        Map<Long, com.b2c.flash_sale_b2c_UTC2.image.dto.ImageResponse> variantImageMap =
                (imageService == null || variantIds.isEmpty()) ? Map.of() :
                        imageService.getPrimaryImagesByOwnerIds(ImageOwnerType.VARIANT, variantIds);
        Map<Long, com.b2c.flash_sale_b2c_UTC2.image.dto.ImageResponse> productImageMap =
                (imageService == null || productIds.isEmpty()) ? Map.of() :
                        imageService.getPrimaryImagesByOwnerIds(ImageOwnerType.PRODUCT, productIds);

        int count = Math.min(items.size(), itemResponses.size());
        for (int i = 0; i < count; i++) {
            OrderItem item = items.get(i);
            OrderItemResponse dto = itemResponses.get(i);
            if (dto != null && item.getVariant() != null) {
                String img = null;
                if (variantImageMap != null && variantImageMap.containsKey(item.getVariant().getId())) {
                    var imgResp = variantImageMap.get(item.getVariant().getId());
                    if (imgResp != null) {
                        img = imgResp.getUrl();
                    }
                }
                if (img == null && item.getVariant().getProduct() != null && productImageMap != null
                        && productImageMap.containsKey(item.getVariant().getProduct().getId())) {
                    var imgResp = productImageMap.get(item.getVariant().getProduct().getId());
                    if (imgResp != null) {
                        img = imgResp.getUrl();
                    }
                }
                dto.setImageUrl(img);
            }
        }

        return itemResponses;
    }

    @Override
    @Transactional
    public OrderResponse updatePaymentMethod(
            Long buyerId,
            Long orderId,
            com.b2c.flash_sale_b2c_UTC2.order.dto.UpdatePaymentMethodRequest request
    ) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        if (!order.getBuyer().getId().equals(buyerId)) {
            throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
        }

        String method = request.getPaymentMethod().trim().toUpperCase();
        if (!"COD".equals(method) && !"ZALOPAY".equals(method) && !"CREDIT_CARD".equals(method)) {
            throw new BusinessException(OrderErrorCode.INVALID_STATUS_TRANSITION);
        }

        if ("PENDING_PAYMENT".equals(order.getStatus()) || "PAYMENT_FAILED".equals(order.getStatus())) {
            if ("COD".equals(method) || "CREDIT_CARD".equals(method)) {
                order.setStatus("PENDING");
            }
            order.setUpdatedAt(Instant.now());
            order = orderRepository.save(order);
        } else if (!"PENDING".equals(order.getStatus())) {
            throw new BusinessException(OrderErrorCode.INVALID_STATUS_TRANSITION);
        }

        if ("CREDIT_CARD".equals(method)) {
            Instant now = Instant.now();
            var existing = paymentRepository.findByOrderId(order.getId());
            if (existing.isEmpty()) {
                var payment = com.b2c.flash_sale_b2c_UTC2.payment.entity.Payment.builder()
                        .order(order)
                        .paymentMethod("CREDIT_CARD")
                        .transactionCode("CC-" + order.getOrderCode() + "-" + System.currentTimeMillis())
                        .amount(order.getTotalAmount())
                        .status("PAID")
                        .paidAt(now)
                        .build();
                paymentRepository.save(payment);
            } else {
                var payment = existing.get(0);
                payment.setPaymentMethod("CREDIT_CARD");
                payment.setStatus("PAID");
                payment.setPaidAt(now);
                paymentRepository.save(payment);
            }
        }

        OrderResponse enriched = getBuyerOrderDetail(buyerId, order.getId());

        if (wsBroadcaster != null) {
            try {
                if (order.getStore() != null) {
                    wsBroadcaster.broadcastNewOrderToStore(order.getStore().getId(), enriched);
                }
                if (order.getBuyer() != null && order.getBuyer().getEmail() != null) {
                    wsBroadcaster.sendOrderStatusUpdateToUser(
                            order.getBuyer().getEmail(),
                            order.getOrderCode(),
                            order.getId(),
                            order.getStatus()
                    );
                }
            } catch (Exception e) {
                log.warn("[WS] Failed to broadcast payment-method update for orderId={}: {}", orderId, e.getMessage());
            }
        }

        return enriched;
    }

    @Override
    @Transactional(readOnly = true)
    public com.b2c.flash_sale_b2c_UTC2.order.dto.OrderFailedDetailResponse getOrderFailedDetail(Long buyerId, String orderCode) {
        List<Order> orders = loadOwnedOrdersByCsv(buyerId, orderCode);
        Order first = orders.get(0);
        BigDecimal grandTotal = orders.stream()
                .map(Order::getTotalAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String paymentMethod = "ZALOPAY";
        var payments = paymentRepository.findByOrderId(first.getId());
        if (!payments.isEmpty() && payments.get(0).getPaymentMethod() != null) {
            paymentMethod = payments.get(0).getPaymentMethod();
        }

        return com.b2c.flash_sale_b2c_UTC2.order.dto.OrderFailedDetailResponse.builder()
                .orderCodes(orders.stream().map(Order::getOrderCode).toList())
                .transactionId(first.getOrderCode())
                .grandTotal(grandTotal)
                .heldUntil(first.getExpiresAt() != null ? first.getExpiresAt() : Instant.now().plusSeconds(900))
                .rejectionReason("Giao dịch thanh toán chưa hoàn tất hoặc bị từ chối.")
                .address(com.b2c.flash_sale_b2c_UTC2.order.dto.OrderFailedDetailResponse.AddressDto.builder()
                        .recipientName(first.getRecipientName())
                        .recipientPhone(first.getRecipientPhone())
                        .addressText(first.getShippingAddressText())
                        .build())
                .paymentMethod(paymentMethod)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public com.b2c.flash_sale_b2c_UTC2.order.dto.OrderExpiredDetailResponse getOrderExpiredDetail(Long buyerId, String orderCode) {
        List<Order> orders = loadOwnedOrdersByCsv(buyerId, orderCode);
        Order first = orders.get(0);

        List<String> itemSummaries = new ArrayList<>();
        int totalItems = 0;
        for (Order o : orders) {
            List<OrderItem> items = orderItemRepository.findByOrderId(o.getId());
            totalItems += items.size();
            String storeName = o.getStore() != null ? o.getStore().getStoreName() : "";
            for (OrderItem item : items) {
                itemSummaries.add(storeName.isBlank()
                        ? item.getProductName()
                        : item.getProductName() + " (" + storeName + ")");
            }
        }

        List<String> restoredBenefits = new ArrayList<>();
        restoredBenefits.add("Tồn kho Flash Sale đã được hoàn trả về hệ thống.");
        boolean hasVoucher = orders.stream().anyMatch(o -> o.getVoucher() != null);
        if (hasVoucher) {
            restoredBenefits.add("Mã giảm giá đã được hoàn lại vào tài khoản của bạn.");
        }

        return com.b2c.flash_sale_b2c_UTC2.order.dto.OrderExpiredDetailResponse.builder()
                .orderCodes(orders.stream().map(Order::getOrderCode).toList())
                .cartItemCount(totalItems)
                .cartItemSummary(String.join(", ", itemSummaries))
                .restoredBenefits(restoredBenefits)
                .expiredAt(first.getExpiresAt() != null ? first.getExpiresAt() : Instant.now())
                .holdDurationMinutes(15)
                .build();
    }

    private List<Order> loadOwnedOrdersByCsv(Long buyerId, String orderCode) {
        if (orderCode == null || orderCode.isBlank()) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        List<String> codes = Arrays.stream(orderCode.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        if (codes.isEmpty()) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        List<Order> orders = new ArrayList<>();
        for (String code : codes) {
            Order order = orderRepository.findByOrderCode(code)
                    .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
            if (!order.getBuyer().getId().equals(buyerId)) {
                throw new BusinessException(OrderErrorCode.ORDER_ACCESS_DENIED);
            }
            orders.add(order);
        }
        return orders;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getBuyerOrdersByCodes(Long buyerId, String codes) {
        List<Order> orders = loadOwnedOrdersByCsv(buyerId, codes);
        return orders.stream()
                .map(o -> getBuyerOrderDetail(buyerId, o.getId()))
                .toList();
    }
}
