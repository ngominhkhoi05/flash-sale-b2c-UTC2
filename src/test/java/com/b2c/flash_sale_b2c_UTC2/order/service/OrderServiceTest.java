package com.b2c.flash_sale_b2c_UTC2.order.service;

import com.b2c.flash_sale_b2c_UTC2.cart.repository.CartItemRepository;
import com.b2c.flash_sale_b2c_UTC2.cart.repository.CartRepository;
import com.b2c.flash_sale_b2c_UTC2.common.api.PageResponse;
import com.b2c.flash_sale_b2c_UTC2.common.exception.BusinessException;
import com.b2c.flash_sale_b2c_UTC2.image.dto.ImageResponse;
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
import com.b2c.flash_sale_b2c_UTC2.order.mapper.OrderMapper;
import com.b2c.flash_sale_b2c_UTC2.order.repository.OrderItemRepository;
import com.b2c.flash_sale_b2c_UTC2.order.repository.OrderRepository;
import com.b2c.flash_sale_b2c_UTC2.payment.repository.PaymentRepository;
import com.b2c.flash_sale_b2c_UTC2.payment.service.PaymentService;
import com.b2c.flash_sale_b2c_UTC2.product.entity.Product;
import com.b2c.flash_sale_b2c_UTC2.product.entity.ProductVariant;
import com.b2c.flash_sale_b2c_UTC2.product.repository.ProductVariantRepository;
import com.b2c.flash_sale_b2c_UTC2.store.entity.Store;
import com.b2c.flash_sale_b2c_UTC2.store.enums.StoreTier;
import com.b2c.flash_sale_b2c_UTC2.store.repository.StoreRepository;
import com.b2c.flash_sale_b2c_UTC2.user.entity.Address;
import com.b2c.flash_sale_b2c_UTC2.user.entity.User;
import com.b2c.flash_sale_b2c_UTC2.user.exception.UserErrorCode;
import com.b2c.flash_sale_b2c_UTC2.user.repository.AddressRepository;
import com.b2c.flash_sale_b2c_UTC2.user.repository.UserRepository;
import com.b2c.flash_sale_b2c_UTC2.voucher.entity.Voucher;
import com.b2c.flash_sale_b2c_UTC2.voucher.entity.VoucherUsage;
import com.b2c.flash_sale_b2c_UTC2.voucher.repository.VoucherRepository;
import com.b2c.flash_sale_b2c_UTC2.voucher.repository.VoucherUsageRepository;
import com.b2c.flash_sale_b2c_UTC2.voucher.service.VoucherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.ArgumentCaptor;
import com.b2c.flash_sale_b2c_UTC2.config.CheckoutProperties;
import com.b2c.flash_sale_b2c_UTC2.voucher.exception.VoucherErrorCode;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private AddressRepository addressRepository;

    @Mock
    private ProductVariantRepository productVariantRepository;

    @Mock
    private VoucherRepository voucherRepository;

    @Mock
    private VoucherUsageRepository voucherUsageRepository;

    @Mock
    private VoucherService voucherService;

    @Mock
    private CartRepository cartRepository;

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private OrderMapper orderMapper;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentService paymentService;

    @Mock
    private ImageService imageService;

    @Spy
    private CheckoutProperties checkoutProperties = new CheckoutProperties();

    @InjectMocks
    private OrderServiceImpl orderService;

    private User buyer;
    private Store store;
    private Address address;
    private Product product;
    private ProductVariant variant;

    @BeforeEach
    void setUp() {
        buyer = User.builder().id(1L).email("buyer@example.com").build();
        store = Store.builder().id(10L).storeName("Shop UTC2").status("APPROVED").defaultCommissionRate(new BigDecimal("0.0500")).build();

        address = Address.builder()
                .id(100L)
                .user(buyer)
                .contactName("Nguyễn Văn A")
                .phone("0987654321")
                .province("TP.HCM")
                .district("Quận 9")
                .ward("Tăng Nhơn Phú A")
                .detailAddress("123 Lê Văn Việt")
                .build();

        product = Product.builder().id(50L).name("Laptop UTC2").store(store).build();
        variant = ProductVariant.builder()
                .id(500L)
                .product(product)
                .variantName("i7 / 16GB")
                .originalPrice(new BigDecimal("20000000.00"))
                .stockQuantity(10)
                .build();
    }

    @Test
    @DisplayName("Đặt hàng thành công với địa chỉ chính chủ và trừ tồn kho gốc")
    void createOrders_Success() {
        CheckoutItemRequest itemReq = CheckoutItemRequest.builder().variantId(500L).quantity(1).build();
        CheckoutStoreOrderRequest storeReq = CheckoutStoreOrderRequest.builder().storeId(10L).items(List.of(itemReq)).build();
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("ZALOPAY").shippingAddressId(100L).storeOrders(List.of(storeReq)).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(100L)).thenReturn(Optional.of(address));
        when(storeRepository.findById(10L)).thenReturn(Optional.of(store));
        when(productVariantRepository.findById(500L)).thenReturn(Optional.of(variant));
        when(cartRepository.findByUserId(1L)).thenReturn(Optional.empty());

        Order savedOrder = Order.builder().id(1000L).orderCode("ORD-12345").buyer(buyer).store(store).subtotalAmount(new BigDecimal("20000000.00")).totalAmount(new BigDecimal("20000000.00")).build();
        when(orderRepository.save(any(Order.class))).thenReturn(savedOrder);
        when(orderMapper.toResponse(any(Order.class))).thenReturn(OrderResponse.builder().id(1000L).orderCode("ORD-12345").build());

        List<OrderResponse> responses = orderService.createOrders(1L, request);

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals(9, variant.getStockQuantity()); // Tồn kho giảm từ 10 -> 9
        verify(productVariantRepository).save(variant);
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    @DisplayName("Đặt hàng thất bại khi địa chỉ không thuộc quyền sở hữu của Buyer (403)")
    void createOrders_ShouldThrowException_WhenAddressNotOwned() {
        User anotherUser = User.builder().id(999L).build();
        Address anotherAddress = Address.builder().id(200L).user(anotherUser).build();

        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("ZALOPAY").shippingAddressId(200L).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(200L)).thenReturn(Optional.of(anotherAddress));

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.createOrders(1L, request));
        assertEquals(UserErrorCode.ADDRESS_ACCESS_DENIED.getCode(), exception.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Hủy đơn hàng chưa thanh toán hoàn trả lại số kho tương ứng")
    void cancelOrder_Success_ShouldRestoreStock() {
        Order pendingOrder = Order.builder().id(1000L).buyer(buyer).store(store).status("PENDING_PAYMENT").build();
        OrderItem item = OrderItem.builder().id(5000L).order(pendingOrder).variant(variant).quantity(2).build();

        when(orderRepository.findById(1000L)).thenReturn(Optional.of(pendingOrder));
        when(orderItemRepository.findByOrderId(1000L)).thenReturn(List.of(item));
        when(orderRepository.save(any(Order.class))).thenReturn(pendingOrder);
        when(orderMapper.toResponse(pendingOrder)).thenReturn(OrderResponse.builder().id(1000L).status("CANCELLED").build());

        OrderResponse response = orderService.cancelOrder(1L, 1000L);

        assertNotNull(response);
        assertEquals(12, variant.getStockQuantity()); // Tồn kho hoàn trả từ 10 -> 12
        verify(productVariantRepository).save(variant);
        verify(voucherService).rollbackVoucherUsage(1000L);
        assertEquals("CANCELLED", pendingOrder.getStatus());
    }

    @Test
    @DisplayName("Seller hủy đơn hàng hoàn trả lại số kho và bồi hoàn voucher tương ứng")
    void updateOrderStatusBySeller_Cancel_ShouldRestoreStockAndVoucher() {
        User sellerUser = User.builder().id(2L).build();
        Store sellerStore = Store.builder().id(10L).user(sellerUser).build();

        Order order = Order.builder().id(1000L).store(sellerStore).status("PENDING_PAYMENT").build();
        OrderItem item = OrderItem.builder().id(5000L).order(order).variant(variant).quantity(3).build();
        UpdateOrderStatusRequest request = UpdateOrderStatusRequest.builder().status("CANCELLED").build();

        when(storeRepository.findByUserId(2L)).thenReturn(Optional.of(sellerStore));
        when(orderRepository.findById(1000L)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(1000L)).thenReturn(List.of(item));
        when(orderRepository.save(any(Order.class))).thenReturn(order);
        when(orderMapper.toResponse(order)).thenReturn(OrderResponse.builder().id(1000L).status("CANCELLED").build());

        OrderResponse response = orderService.updateOrderStatusBySeller(2L, 1000L, request);

        assertNotNull(response);
        assertEquals(13, variant.getStockQuantity()); // 10 -> 13
        verify(productVariantRepository).save(variant);
        verify(voucherService).rollbackVoucherUsage(1000L);
        assertEquals("CANCELLED", order.getStatus());
    }

    @Test
    @DisplayName("Seller cập nhật trạng thái đơn hàng thành công")
    void updateOrderStatusBySeller_Success() {
        User sellerUser = User.builder().id(2L).build();
        Store sellerStore = Store.builder().id(10L).user(sellerUser).build();

        Order order = Order.builder().id(1000L).store(sellerStore).status("PAID").build();
        UpdateOrderStatusRequest request = UpdateOrderStatusRequest.builder().status("SHIPPED").build();

        when(storeRepository.findByUserId(2L)).thenReturn(Optional.of(sellerStore));
        when(orderRepository.findById(1000L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenReturn(order);
        when(orderMapper.toResponse(order)).thenReturn(OrderResponse.builder().id(1000L).status("SHIPPED").build());

        OrderResponse response = orderService.updateOrderStatusBySeller(2L, 1000L, request);

        assertNotNull(response);
        assertEquals("SHIPPED", order.getStatus());
        verify(orderRepository).save(order);
        verify(voucherService, never()).rollbackVoucherUsage(any());
    }

    @Test
    @DisplayName("Tạo đơn hàng ném lỗi khi tồn kho biến thể không đủ (INSUFFICIENT_VARIANT_STOCK)")
    void createOrders_ThrowsException_WhenInsufficientVariantStock() {
        CheckoutItemRequest itemReq = CheckoutItemRequest.builder().variantId(500L).quantity(25).build(); // 25 > 10 stock
        CheckoutStoreOrderRequest storeReq = CheckoutStoreOrderRequest.builder().storeId(10L).items(List.of(itemReq)).build();
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("ZALOPAY").shippingAddressId(100L).storeOrders(List.of(storeReq)).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(100L)).thenReturn(Optional.of(address));
        when(storeRepository.findById(10L)).thenReturn(Optional.of(store));
        when(productVariantRepository.findById(500L)).thenReturn(Optional.of(variant));

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.createOrders(1L, request));
        assertEquals(OrderErrorCode.INSUFFICIENT_VARIANT_STOCK.getCode(), exception.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tạo đơn hàng ném lỗi khi danh sách món hàng rỗng (EMPTY_ORDER_ITEMS)")
    void createOrders_ThrowsException_WhenEmptyItems() {
        CheckoutStoreOrderRequest storeReq = CheckoutStoreOrderRequest.builder().storeId(10L).items(List.of()).build();
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("ZALOPAY").shippingAddressId(100L).storeOrders(List.of(storeReq)).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(100L)).thenReturn(Optional.of(address));
        when(storeRepository.findById(10L)).thenReturn(Optional.of(store));

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.createOrders(1L, request));
        assertEquals(OrderErrorCode.EMPTY_ORDER_ITEMS.getCode(), exception.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tạo đơn hàng có áp dụng Voucher thành công")
    void createOrders_Success_WithVoucher() {
        CheckoutItemRequest itemReq = CheckoutItemRequest.builder().variantId(500L).quantity(2).build();
        CheckoutStoreOrderRequest storeReq = CheckoutStoreOrderRequest.builder()
                .storeId(10L)
                .voucherCode("DISCOUNT50")
                .items(List.of(itemReq))
                .build();
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("ZALOPAY").shippingAddressId(100L).storeOrders(List.of(storeReq)).build();

        Voucher voucher = Voucher.builder().id(200L).code("DISCOUNT50").store(store).usedQuantity(1).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(100L)).thenReturn(Optional.of(address));
        when(storeRepository.findById(10L)).thenReturn(Optional.of(store));
        when(productVariantRepository.findById(500L)).thenReturn(Optional.of(variant));
        when(voucherService.validateVoucherForOrder(eq("DISCOUNT50"), eq(1L), eq(10L), any(BigDecimal.class)))
                .thenReturn(voucher);
        when(voucherService.calculateDiscountAmount(eq(voucher), any(BigDecimal.class)))
                .thenReturn(new BigDecimal("50000.00"));

        Order mockOrder = Order.builder().id(1000L).orderCode("ORD-123").store(store).totalAmount(new BigDecimal("250000.00")).build();
        when(orderRepository.save(any(Order.class))).thenReturn(mockOrder);
        when(orderMapper.toResponse(any(Order.class))).thenReturn(OrderResponse.builder().id(1000L).build());
        when(orderMapper.toItemResponseList(any())).thenReturn(List.of());

        List<OrderResponse> responses = orderService.createOrders(1L, request);

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals(2, voucher.getUsedQuantity()); // 1 -> 2
        verify(voucherRepository).save(voucher);
        verify(voucherUsageRepository).save(any(VoucherUsage.class));
    }

    @Test
    @DisplayName("Lấy danh sách đơn hàng của Buyer thành công")
    void getBuyerOrders_Success() {
        Order order = Order.builder().id(1000L).buyer(buyer).build();
        Page<Order> orderPage = new PageImpl<>(List.of(order));
        Pageable pageable = PageRequest.of(0, 10);

        when(orderRepository.findByBuyerId(1L, pageable)).thenReturn(orderPage);
        when(orderMapper.toResponse(order)).thenReturn(OrderResponse.builder().id(1000L).build());
        when(orderItemRepository.findByOrderId(1000L)).thenReturn(List.of());

        PageResponse<OrderResponse> response = orderService.getBuyerOrders(1L, pageable);

        assertNotNull(response);
        assertEquals(1, response.getTotalElements());
    }

    @Test
    @DisplayName("Xem chi tiết đơn hàng thành công")
    void getBuyerOrderDetail_Success() {
        Order order = Order.builder().id(1000L).buyer(buyer).build();

        when(orderRepository.findById(1000L)).thenReturn(Optional.of(order));
        when(orderMapper.toResponse(order)).thenReturn(OrderResponse.builder().id(1000L).build());
        when(orderItemRepository.findByOrderId(1000L)).thenReturn(List.of());

        OrderResponse response = orderService.getBuyerOrderDetail(1L, 1000L);

        assertNotNull(response);
        assertEquals(1000L, response.getId());
    }

    @Test
    @DisplayName("Xem chi tiết đơn hàng ném lỗi khi không phải chủ đơn (ORDER_ACCESS_DENIED)")
    void getBuyerOrderDetail_ThrowsException_WhenNotOwned() {
        User otherBuyer = User.builder().id(999L).build();
        Order order = Order.builder().id(1000L).buyer(otherBuyer).build();

        when(orderRepository.findById(1000L)).thenReturn(Optional.of(order));

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.getBuyerOrderDetail(1L, 1000L));
        assertEquals(OrderErrorCode.ORDER_ACCESS_DENIED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Hủy đơn ném lỗi khi không phải chủ đơn (ORDER_ACCESS_DENIED)")
    void cancelOrder_ThrowsException_WhenNotOwned() {
        User otherBuyer = User.builder().id(999L).build();
        Order order = Order.builder().id(1000L).buyer(otherBuyer).status("PENDING_PAYMENT").build();

        when(orderRepository.findById(1000L)).thenReturn(Optional.of(order));

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.cancelOrder(1L, 1000L));
        assertEquals(OrderErrorCode.ORDER_ACCESS_DENIED.getCode(), exception.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Hủy đơn ném lỗi khi trạng thái không hợp lệ (INVALID_STATUS_TRANSITION)")
    void cancelOrder_ThrowsException_WhenInvalidStatus() {
        Order order = Order.builder().id(1000L).buyer(buyer).status("SHIPPED").build();

        when(orderRepository.findById(1000L)).thenReturn(Optional.of(order));

        BusinessException exception = assertThrows(BusinessException.class, () -> orderService.cancelOrder(1L, 1000L));
        assertEquals(OrderErrorCode.INVALID_STATUS_TRANSITION.getCode(), exception.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Lấy danh sách đơn hàng của Seller thành công")
    void getSellerOrders_Success() {
        User sellerUser = User.builder().id(2L).build();
        Store sellerStore = Store.builder().id(10L).user(sellerUser).build();
        Order order = Order.builder().id(1000L).store(sellerStore).build();
        Page<Order> page = new PageImpl<>(List.of(order));
        Pageable pageable = PageRequest.of(0, 10);

        when(storeRepository.findByUserId(2L)).thenReturn(Optional.of(sellerStore));
        when(orderRepository.findByStoreId(10L, pageable)).thenReturn(page);
        when(orderMapper.toResponse(order)).thenReturn(OrderResponse.builder().id(1000L).build());
        when(orderItemRepository.findByOrderId(1000L)).thenReturn(List.of());

        PageResponse<OrderResponse> response = orderService.getSellerOrders(2L, pageable);

        assertNotNull(response);
        assertEquals(1, response.getTotalElements());
    }

    @Test
    @DisplayName("Seller cập nhật trạng thái đơn ném lỗi khi đơn không thuộc shop mình (ORDER_ACCESS_DENIED)")
    void updateOrderStatusBySeller_ThrowsException_WhenOrderNotBelongsToStore() {
        User sellerUser = User.builder().id(2L).build();
        Store sellerStore = Store.builder().id(10L).user(sellerUser).build();
        Store anotherStore = Store.builder().id(999L).build();
        Order order = Order.builder().id(1000L).store(anotherStore).status("PAID").build();

        UpdateOrderStatusRequest request = UpdateOrderStatusRequest.builder().status("SHIPPED").build();

        when(storeRepository.findByUserId(2L)).thenReturn(Optional.of(sellerStore));
        when(orderRepository.findById(1000L)).thenReturn(Optional.of(order));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                orderService.updateOrderStatusBySeller(2L, 1000L, request));
        assertEquals(OrderErrorCode.ORDER_ACCESS_DENIED.getCode(), exception.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("getOrderQrDetail: Single order thành công với store OfficialMall và item summary")
    void getOrderQrDetail_SingleOrder_Success() {
        Long buyerId = 1L;
        String orderCode = "FS-261001-A7K2Q";

        User buyer = User.builder().id(buyerId).build();
        Store store = Store.builder().id(10L).storeName("Shop ABC").tier(StoreTier.OFFICIAL_MALL).build();
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(300);

        Order order = Order.builder()
                .id(100L)
                .orderCode(orderCode)
                .buyer(buyer)
                .store(store)
                .totalAmount(new BigDecimal("199000"))
                .expiresAt(expiresAt)
                .createdAt(now)
                .build();

        OrderItem item1 = OrderItem.builder().id(1L).productName("Áo thun nam").quantity(2).build();
        OrderItem item2 = OrderItem.builder().id(2L).productName("Quần dài").quantity(1).build();

        when(orderRepository.findByOrderCode(orderCode)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(100L)).thenReturn(List.of(item1, item2));

        QrOrderDetailResponse response = orderService.getOrderQrDetail(buyerId, orderCode);

        assertNotNull(response);
        assertEquals(orderCode, response.getOrderCode());
        assertEquals(new BigDecimal("199000"), response.getAmount());
        assertEquals(new BigDecimal("199000"), response.getTotalAmount());
        assertEquals(expiresAt, response.getExpiresAt());
        assertEquals(expiresAt, response.getPaymentExpiry());
        assertTrue(response.getQrCodeUrl().startsWith("data:image/png;base64,"));
        assertTrue(response.getPaymentUrl().contains("zalopay.vn"));
        assertEquals(1, response.getShopOrders().size());

        QrShopOrderResponse shopOrder = response.getShopOrders().get(0);
        assertEquals(10L, shopOrder.getStoreId());
        assertEquals("Shop ABC", shopOrder.getStoreName());
        assertEquals("OfficialMall", shopOrder.getStoreBadge());
        assertEquals("Áo thun nam × 2, Quần dài × 1", shopOrder.getItemSummary());
    }

    @Test
    @DisplayName("getOrderQrDetail: Multiple orders (tách giỏ hàng) thành công và tổng hợp số tiền")
    void getOrderQrDetail_MultipleOrders_Success() {
        Long buyerId = 1L;
        String orderCodeParam = "ORD-STORE-A, ORD-STORE-B";

        User buyer = User.builder().id(buyerId).build();
        Store storeA = Store.builder().id(10L).storeName("Shop A").tier(StoreTier.PREFERRED).build();
        Store storeB = Store.builder().id(20L).storeName("Shop B").tier(StoreTier.NORMAL).build();

        Instant now = Instant.now();
        Instant expiresAtA = now.plusSeconds(500);
        Instant expiresAtB = now.plusSeconds(300);

        Order orderA = Order.builder()
                .id(101L)
                .orderCode("ORD-STORE-A")
                .buyer(buyer)
                .store(storeA)
                .totalAmount(new BigDecimal("100000"))
                .expiresAt(expiresAtA)
                .createdAt(now)
                .build();

        Order orderB = Order.builder()
                .id(102L)
                .orderCode("ORD-STORE-B")
                .buyer(buyer)
                .store(storeB)
                .totalAmount(new BigDecimal("50000"))
                .expiresAt(expiresAtB)
                .createdAt(now)
                .build();

        when(orderRepository.findByOrderCode("ORD-STORE-A")).thenReturn(Optional.of(orderA));
        when(orderRepository.findByOrderCode("ORD-STORE-B")).thenReturn(Optional.of(orderB));
        when(orderItemRepository.findByOrderId(101L)).thenReturn(List.of(
                OrderItem.builder().productName("Sản phẩm A").quantity(1).build()
        ));
        when(orderItemRepository.findByOrderId(102L)).thenReturn(List.of(
                OrderItem.builder().productName("Sản phẩm B").quantity(2).build()
        ));

        QrOrderDetailResponse response = orderService.getOrderQrDetail(buyerId, orderCodeParam);

        assertNotNull(response);
        assertEquals(new BigDecimal("150000"), response.getTotalAmount());
        assertEquals(expiresAtB, response.getExpiresAt()); // Earlier expiry
        assertEquals(2, response.getShopOrders().size());
        assertEquals("Mall", response.getShopOrders().get(0).getStoreBadge());
        assertEquals("", response.getShopOrders().get(1).getStoreBadge());
    }

    @Test
    @DisplayName("getOrderQrDetail: Ném lỗi ORDER_NOT_FOUND khi mã đơn không tồn tại")
    void getOrderQrDetail_OrderNotFound_ThrowsException() {
        when(orderRepository.findByOrderCode("NON_EXISTING")).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () ->
                orderService.getOrderQrDetail(1L, "NON_EXISTING"));
        assertEquals(OrderErrorCode.ORDER_NOT_FOUND.getCode(), ex.getErrorCode().getCode());
    }

    @Test
    @DisplayName("getOrderQrDetail: Ném lỗi ORDER_ACCESS_DENIED khi đơn không thuộc về buyer")
    void getOrderQrDetail_NotOwner_ThrowsException() {
        User anotherBuyer = User.builder().id(999L).build();
        Order order = Order.builder()
                .id(100L)
                .orderCode("ORD-OTHER")
                .buyer(anotherBuyer)
                .build();

        when(orderRepository.findByOrderCode("ORD-OTHER")).thenReturn(Optional.of(order));

        BusinessException ex = assertThrows(BusinessException.class, () ->
                orderService.getOrderQrDetail(1L, "ORD-OTHER"));
        assertEquals(OrderErrorCode.ORDER_ACCESS_DENIED.getCode(), ex.getErrorCode().getCode());
    }

    @Test
    @DisplayName("getBuyerOrderDetail: Làm giàu imageUrl cho từng order item thành công")
    void getBuyerOrderDetail_EnrichesImageUrl_Success() {
        Long buyerId = 1L;
        Long orderId = 100L;

        User buyerUser = User.builder().id(buyerId).build();
        Order order = Order.builder().id(orderId).buyer(buyerUser).build();

        ProductVariant testVariant = ProductVariant.builder().id(500L).product(Product.builder().id(50L).build()).build();
        OrderItem item = OrderItem.builder().id(10L).order(order).variant(testVariant).productName("Áo thun").quantity(1).build();

        OrderItemResponse itemDto = OrderItemResponse.builder().id(10L).variantId(500L).productName("Áo thun").quantity(1).build();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderMapper.toResponse(order)).thenReturn(OrderResponse.builder().id(orderId).build());
        when(orderItemRepository.findByOrderId(orderId)).thenReturn(List.of(item));
        when(orderMapper.toItemResponseList(List.of(item))).thenReturn(List.of(itemDto));

        ImageResponse imgResp = ImageResponse.builder().url("https://res.cloudinary.com/demo/image/upload/sample.jpg").build();
        when(imageService.getPrimaryImagesByOwnerIds(eq(ImageOwnerType.VARIANT), anyList()))
                .thenReturn(Map.of(500L, imgResp));

        OrderResponse response = orderService.getBuyerOrderDetail(buyerId, orderId);

        assertNotNull(response);
        assertEquals(1, response.getItems().size());
        assertEquals("https://res.cloudinary.com/demo/image/upload/sample.jpg", response.getItems().get(0).getImageUrl());
    }

    // ===================== Checkout contract (FE handoff 2026-12-16) =====================

    private List<Order> stubOrderSaveCapturing() {
        List<Order> saved = new ArrayList<>();
        AtomicLong ids = new AtomicLong(1000L);
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            if (o.getId() == null) {
                o.setId(ids.getAndIncrement());
            }
            saved.add(o);
            return o;
        });
        when(orderMapper.toResponse(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            return OrderResponse.builder().id(o.getId()).status(o.getStatus())
                    .totalAmount(o.getTotalAmount()).buyerNote(o.getBuyerNote()).build();
        });
        return saved;
    }

    @Test
    @DisplayName("BE-1: checkout COD tự xác nhận từng đơn trong cùng transaction, không giữ chỗ TTL")
    void createOrders_Cod_ConfirmsOrders() {
        CheckoutItemRequest itemReq = CheckoutItemRequest.builder().variantId(500L).quantity(1).build();
        CheckoutStoreOrderRequest storeReq = CheckoutStoreOrderRequest.builder().storeId(10L).items(List.of(itemReq)).build();
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("cod")
                .shippingAddressId(100L).storeOrders(List.of(storeReq)).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(100L)).thenReturn(Optional.of(address));
        when(storeRepository.findById(10L)).thenReturn(Optional.of(store));
        when(productVariantRepository.findById(500L)).thenReturn(Optional.of(variant));
        List<Order> saved = stubOrderSaveCapturing();

        List<OrderResponse> responses = orderService.createOrders(1L, request);

        verify(paymentService).confirmCodPayment(1L, 1000L);
        verify(paymentService, never()).createZaloPayPayment(any(), any());
        assertEquals("CONFIRMED", responses.get(0).getStatus());
        assertEquals("COD", responses.get(0).getPaymentMethod());
        assertNull(saved.get(0).getExpiresAt());
        assertNotNull(saved.get(0).getCheckoutCode());
    }

    @Test
    @DisplayName("BE-1: paymentMethod ngoài ZALOPAY/COD bị từ chối (ORDER_400_5)")
    void createOrders_InvalidPaymentMethod_Throws() {
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("VNPAY").shippingAddressId(100L).build();

        BusinessException ex = assertThrows(BusinessException.class, () -> orderService.createOrders(1L, request));
        assertEquals(OrderErrorCode.INVALID_PAYMENT_METHOD.getCode(), ex.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("BE-2/3/4/5: voucher sàn phân bổ theo tỉ lệ, cộng phí ship + VibeCare, lưu ghi chú, +1 lượt dùng")
    void createOrders_PlatformVoucher_AllocatesAndAppliesFees() {
        Store store2 = Store.builder().id(11L).storeName("Shop B").status("APPROVED")
                .defaultCommissionRate(new BigDecimal("0.0500")).build();
        ProductVariant variantA = ProductVariant.builder().id(601L).variantName("A")
                .product(Product.builder().id(61L).name("SP A").store(store).build())
                .originalPrice(new BigDecimal("200000.00")).stockQuantity(5).build();
        ProductVariant variantB = ProductVariant.builder().id(602L).variantName("B")
                .product(Product.builder().id(62L).name("SP B").store(store2).build())
                .originalPrice(new BigDecimal("100000.00")).stockQuantity(5).build();

        CheckoutStoreOrderRequest reqA = CheckoutStoreOrderRequest.builder().storeId(10L)
                .items(List.of(CheckoutItemRequest.builder().variantId(601L).quantity(1).build()))
                .buyerNote("  Giao giờ hành chính  ").vibeCare(true).build();
        CheckoutStoreOrderRequest reqB = CheckoutStoreOrderRequest.builder().storeId(11L)
                .items(List.of(CheckoutItemRequest.builder().variantId(602L).quantity(1).build())).build();
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("ZALOPAY").shippingAddressId(100L)
                .platformVoucherCode("VIBE30K").storeOrders(List.of(reqA, reqB)).build();

        Voucher platform = Voucher.builder().id(7L).code("VIBE30K").usedQuantity(0).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(100L)).thenReturn(Optional.of(address));
        when(storeRepository.findById(10L)).thenReturn(Optional.of(store));
        when(storeRepository.findById(11L)).thenReturn(Optional.of(store2));
        when(productVariantRepository.findById(601L)).thenReturn(Optional.of(variantA));
        when(productVariantRepository.findById(602L)).thenReturn(Optional.of(variantB));
        when(voucherService.validatePlatformVoucherForCheckout(eq("VIBE30K"), eq(1L),
                argThat(a -> a.compareTo(new BigDecimal("300000")) == 0))).thenReturn(platform);
        when(voucherService.calculateDiscountAmount(eq(platform), any(BigDecimal.class)))
                .thenReturn(new BigDecimal("10000.00"));
        List<Order> saved = stubOrderSaveCapturing();

        List<OrderResponse> responses = orderService.createOrders(1L, request);

        assertEquals(2, responses.size());
        Order a = saved.get(0);
        Order b = saved.get(1);

        // Phân bổ 10.000 theo tỉ lệ 200k:100k -> 6.666 + 3.334 (phần dư dồn đơn cuối)
        assertEquals(0, new BigDecimal("6666").compareTo(a.getPlatformVoucherDiscountAmount()));
        assertEquals(0, new BigDecimal("3334").compareTo(b.getPlatformVoucherDiscountAmount()));
        assertEquals(0, new BigDecimal("10000").compareTo(
                a.getPlatformVoucherDiscountAmount().add(b.getPlatformVoucherDiscountAmount())));

        // Phí ship 30k (subtotal < 300k), VibeCare 15k chỉ đơn A
        assertEquals(0, new BigDecimal("30000").compareTo(a.getShippingFee()));
        assertEquals(0, new BigDecimal("15000").compareTo(a.getVibeCareFeeAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(b.getVibeCareFeeAmount()));

        // total = base − voucher sàn + ship + VibeCare
        assertEquals(0, new BigDecimal("238334").compareTo(a.getTotalAmount()));
        assertEquals(0, new BigDecimal("126666").compareTo(b.getTotalAmount()));

        // Sàn chịu voucher sàn: seller = base − hoa hồng(base) + ship
        assertEquals(0, new BigDecimal("220000").compareTo(a.getSellerAmount()));
        assertEquals(0, new BigDecimal("18334").compareTo(a.getPlatformFee()));

        assertEquals("Giao giờ hành chính", a.getBuyerNote());
        assertNull(b.getBuyerNote());
        assertSame(platform, a.getPlatformVoucher());
        assertEquals(a.getCheckoutCode(), b.getCheckoutCode());

        // +1 lượt dùng một lần cho cả checkout, 1 bản ghi usage neo vào đơn đầu
        assertEquals(1, platform.getUsedQuantity());
        verify(voucherRepository, times(1)).save(platform);
        ArgumentCaptor<VoucherUsage> usageCaptor = ArgumentCaptor.forClass(VoucherUsage.class);
        verify(voucherUsageRepository, times(1)).save(usageCaptor.capture());
        assertSame(a, usageCaptor.getValue().getOrder());
        assertEquals(0, new BigDecimal("10000").compareTo(usageCaptor.getValue().getDiscountAmount()));
    }

    @Test
    @DisplayName("BE-2: gửi voucher sàn trong storeOrders[].voucherCode bị từ chối (VOUCHER_400_NOT_STORE)")
    void createOrders_PlatformVoucherInStoreOrder_Throws() {
        CheckoutStoreOrderRequest storeReq = CheckoutStoreOrderRequest.builder().storeId(10L).voucherCode("VIBE30K")
                .items(List.of(CheckoutItemRequest.builder().variantId(500L).quantity(1).build())).build();
        CreateOrderRequest request = CreateOrderRequest.builder().paymentMethod("ZALOPAY").shippingAddressId(100L)
                .storeOrders(List.of(storeReq)).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(addressRepository.findById(100L)).thenReturn(Optional.of(address));
        when(storeRepository.findById(10L)).thenReturn(Optional.of(store));
        when(productVariantRepository.findById(500L)).thenReturn(Optional.of(variant));
        when(voucherService.validateVoucherForOrder(eq("VIBE30K"), eq(1L), eq(10L), any(BigDecimal.class)))
                .thenReturn(Voucher.builder().id(7L).code("VIBE30K").usedQuantity(0).build());

        BusinessException ex = assertThrows(BusinessException.class, () -> orderService.createOrders(1L, request));
        assertEquals(VoucherErrorCode.VOUCHER_NOT_STORE.getCode(), ex.getErrorCode().getCode());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Phân bổ theo tỉ lệ: làm tròn xuống đến đồng, phần dư dồn phần tử cuối")
    void allocateProportionally_RemainderGoesToLast() {
        List<BigDecimal> shares = OrderServiceImpl.allocateProportionally(new BigDecimal("100"),
                List.of(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE));
        assertEquals(List.of(new BigDecimal("33"), new BigDecimal("33"), new BigDecimal("34")), shares);
    }
}
