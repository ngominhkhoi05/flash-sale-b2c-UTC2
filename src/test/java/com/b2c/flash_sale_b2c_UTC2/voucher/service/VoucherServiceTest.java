package com.b2c.flash_sale_b2c_UTC2.voucher.service;

import com.b2c.flash_sale_b2c_UTC2.common.exception.BusinessException;
import com.b2c.flash_sale_b2c_UTC2.store.entity.Store;
import com.b2c.flash_sale_b2c_UTC2.store.exception.StoreErrorCode;
import com.b2c.flash_sale_b2c_UTC2.store.repository.StoreRepository;
import com.b2c.flash_sale_b2c_UTC2.user.entity.User;
import com.b2c.flash_sale_b2c_UTC2.voucher.dto.ApplyVoucherRequest;
import com.b2c.flash_sale_b2c_UTC2.voucher.dto.CreateVoucherRequest;
import com.b2c.flash_sale_b2c_UTC2.voucher.dto.UpdateVoucherRequest;
import com.b2c.flash_sale_b2c_UTC2.voucher.dto.VoucherCalculationResponse;
import com.b2c.flash_sale_b2c_UTC2.voucher.dto.VoucherResponse;
import com.b2c.flash_sale_b2c_UTC2.voucher.entity.Voucher;
import com.b2c.flash_sale_b2c_UTC2.voucher.entity.VoucherUsage;
import com.b2c.flash_sale_b2c_UTC2.voucher.exception.VoucherErrorCode;
import com.b2c.flash_sale_b2c_UTC2.voucher.mapper.VoucherMapper;
import com.b2c.flash_sale_b2c_UTC2.voucher.repository.VoucherRepository;
import com.b2c.flash_sale_b2c_UTC2.voucher.repository.VoucherUsageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VoucherServiceTest {

    @Mock
    private VoucherRepository voucherRepository;

    @Mock
    private VoucherUsageRepository voucherUsageRepository;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private VoucherMapper voucherMapper;

    @Mock
    private com.b2c.flash_sale_b2c_UTC2.voucher.repository.UserVoucherRepository userVoucherRepository;

    @Mock
    private com.b2c.flash_sale_b2c_UTC2.user.repository.UserRepository userRepository;

    @Mock
    private com.b2c.flash_sale_b2c_UTC2.order.repository.OrderRepository orderRepository;

    @InjectMocks
    private VoucherServiceImpl voucherService;

    private User sampleUser;
    private Store sampleStore;
    private Voucher sampleVoucher;

    @BeforeEach
    void setUp() {
        sampleUser = User.builder().id(1L).email("user@example.com").build();
        sampleStore = Store.builder().id(10L).user(sampleUser).storeName("Shop UTC2").status("APPROVED").build();

        sampleVoucher = Voucher.builder()
                .id(100L)
                .code("UTC2DISCOUNT")
                .store(sampleStore)
                .discountType("FIXED_AMOUNT")
                .discountValue(new BigDecimal("50000.00"))
                .minOrderAmount(new BigDecimal("200000.00"))
                .totalQuantity(10)
                .usedQuantity(0)
                .userUsageLimit(1)
                .startTime(Instant.now().minus(1, ChronoUnit.DAYS))
                .endTime(Instant.now().plus(7, ChronoUnit.DAYS))
                .status("ACTIVE")
                .build();
    }

    @Test
    @DisplayName("Tạo voucher thành công với mã hợp lệ")
    void createVoucher_Success() {
        CreateVoucherRequest request = CreateVoucherRequest.builder()
                .code("UTC2DISCOUNT")
                .storeId(10L)
                .discountType("FIXED_AMOUNT")
                .discountValue(new BigDecimal("50000.00"))
                .minOrderAmount(new BigDecimal("200000.00"))
                .totalQuantity(10)
                .startTime(Instant.now().minus(1, ChronoUnit.DAYS))
                .endTime(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();

        when(voucherRepository.existsByCode("UTC2DISCOUNT")).thenReturn(false);
        when(storeRepository.findById(10L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.save(any(Voucher.class))).thenReturn(sampleVoucher);
        when(voucherMapper.toResponse(sampleVoucher)).thenReturn(VoucherResponse.builder().id(100L).code("UTC2DISCOUNT").build());

        VoucherResponse response = voucherService.createVoucher(1L, request);

        assertNotNull(response);
        assertEquals("UTC2DISCOUNT", response.getCode());
        verify(voucherRepository).save(any(Voucher.class));
    }

    @Test
    @DisplayName("Tạo voucher ném lỗi khi mã đã tồn tại")
    void createVoucher_ShouldThrowException_WhenCodeExists() {
        CreateVoucherRequest request = CreateVoucherRequest.builder().code("UTC2DISCOUNT").build();
        when(voucherRepository.existsByCode("UTC2DISCOUNT")).thenReturn(true);

        BusinessException exception = assertThrows(BusinessException.class, () -> voucherService.createVoucher(1L, request));
        assertEquals(VoucherErrorCode.VOUCHER_CODE_EXISTS.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Áp dụng voucher giảm giá cố định thành công")
    void validateAndCalculate_FixedAmount_Success() {
        ApplyVoucherRequest request = ApplyVoucherRequest.builder()
                .code("UTC2DISCOUNT")
                .storeId(10L)
                .subtotalAmount(new BigDecimal("300000.00"))
                .build();

        when(voucherRepository.findByCode("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));
        when(voucherUsageRepository.countByVoucherIdAndUserId(100L, 1L)).thenReturn(0L);

        VoucherCalculationResponse response = voucherService.validateAndCalculate(1L, request);

        assertNotNull(response);
        assertEquals(new BigDecimal("50000.00"), response.getDiscountAmount());
        assertEquals(new BigDecimal("250000.00"), response.getFinalAmount());
    }

    @Test
    @DisplayName("Áp dụng voucher phần trăm áp dụng mức giảm tối đa maxDiscountAmount")
    void validateAndCalculate_PercentDiscount_WithMaxDiscount_Success() {
        Voucher percentVoucher = Voucher.builder()
                .id(101L)
                .code("SALE20")
                .discountType("PERCENT")
                .discountValue(new BigDecimal("20.00")) // 20%
                .maxDiscountAmount(new BigDecimal("30000.00")) // Giảm tối đa 30k
                .totalQuantity(10)
                .usedQuantity(0)
                .userUsageLimit(1)
                .startTime(Instant.now().minus(1, ChronoUnit.DAYS))
                .endTime(Instant.now().plus(7, ChronoUnit.DAYS))
                .status("ACTIVE")
                .build();

        ApplyVoucherRequest request = ApplyVoucherRequest.builder()
                .code("SALE20")
                .subtotalAmount(new BigDecimal("200000.00")) // 20% của 200k = 40k -> Giới hạn max 30k
                .build();

        when(voucherRepository.findByCode("SALE20")).thenReturn(Optional.of(percentVoucher));

        VoucherCalculationResponse response = voucherService.validateAndCalculate(1L, request);

        assertNotNull(response);
        assertEquals(new BigDecimal("30000.00"), response.getDiscountAmount());
        assertEquals(new BigDecimal("170000.00"), response.getFinalAmount());
    }

    @Test
    @DisplayName("Áp dụng voucher ném lỗi khi đã hết hạn")
    void validateVoucher_ShouldThrowException_WhenExpired() {
        Voucher expiredVoucher = Voucher.builder()
                .id(102L)
                .code("EXPIRED")
                .startTime(Instant.now().minus(10, ChronoUnit.DAYS))
                .endTime(Instant.now().minus(1, ChronoUnit.DAYS))
                .status("ACTIVE")
                .build();

        when(voucherRepository.findByCode("EXPIRED")).thenReturn(Optional.of(expiredVoucher));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                voucherService.validateVoucherForOrder("EXPIRED", 1L, 10L, new BigDecimal("100000.00")));
        assertEquals(VoucherErrorCode.VOUCHER_EXPIRED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Áp dụng voucher ném lỗi khi gian hàng không khớp (VOUCHER_STORE_MISMATCH)")
    void validateVoucher_ShouldThrowException_WhenStoreMismatch() {
        when(voucherRepository.findByCode("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                voucherService.validateVoucherForOrder("UTC2DISCOUNT", 1L, 999L, new BigDecimal("300000.00"))); // storeId khác 10L
        assertEquals(VoucherErrorCode.VOUCHER_STORE_MISMATCH.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Bồi hoàn voucher thành công: giảm used_quantity và xóa bản ghi voucher_usages")
    void rollbackVoucherUsage_Success() {
        Voucher voucher = Voucher.builder()
                .id(1L)
                .code("UTC2DISCOUNT")
                .usedQuantity(3)
                .build();

        VoucherUsage usage = VoucherUsage.builder()
                .id(100L)
                .voucher(voucher)
                .discountAmount(new BigDecimal("50000.00"))
                .build();

        when(voucherUsageRepository.findAllByOrderId(1000L)).thenReturn(List.of(usage));

        voucherService.rollbackVoucherUsage(1000L);

        assertEquals(2, voucher.getUsedQuantity());
        verify(voucherRepository).save(voucher);
        verify(voucherUsageRepository).delete(usage);
    }

    @Test
    @DisplayName("Bồi hoàn voucher không ném lỗi khi không tìm thấy voucher_usages")
    void rollbackVoucherUsage_NoUsageFound_ShouldDoNothing() {
        when(voucherUsageRepository.findAllByOrderId(9999L)).thenReturn(List.of());

        assertDoesNotThrow(() -> voucherService.rollbackVoucherUsage(9999L));
        verify(voucherRepository, never()).save(any());
        verify(voucherUsageRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Huỷ đơn neo của voucher sàn khi nhóm checkout còn đơn hiệu lực: chuyển neo, không hoàn lượt")
    void rollbackVoucherUsage_PlatformVoucher_ReanchorsToActiveSibling() {
        Voucher platform = Voucher.builder().id(7L).code("VIBE30K").usedQuantity(5).build();
        com.b2c.flash_sale_b2c_UTC2.order.entity.Order anchor =
                com.b2c.flash_sale_b2c_UTC2.order.entity.Order.builder().id(1000L).checkoutCode("CHK-1").build();
        com.b2c.flash_sale_b2c_UTC2.order.entity.Order sibling =
                com.b2c.flash_sale_b2c_UTC2.order.entity.Order.builder().id(1001L).checkoutCode("CHK-1").build();
        VoucherUsage usage = VoucherUsage.builder().id(1L).voucher(platform).order(anchor)
                .discountAmount(new BigDecimal("30000")).build();

        when(voucherUsageRepository.findAllByOrderId(1000L)).thenReturn(List.of(usage));
        when(orderRepository.findActiveCheckoutSiblingsWithPlatformVoucher("CHK-1", 7L, 1000L))
                .thenReturn(List.of(sibling));

        voucherService.rollbackVoucherUsage(1000L);

        assertEquals(5, platform.getUsedQuantity());
        assertSame(sibling, usage.getOrder());
        verify(voucherUsageRepository).save(usage);
        verify(voucherUsageRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Huỷ đơn cuối cùng của nhóm checkout: hoàn lượt voucher sàn và xoá usage")
    void rollbackVoucherUsage_PlatformVoucher_RollsBackWhenNoActiveSibling() {
        Voucher platform = Voucher.builder().id(7L).code("VIBE30K").usedQuantity(5).build();
        com.b2c.flash_sale_b2c_UTC2.order.entity.Order anchor =
                com.b2c.flash_sale_b2c_UTC2.order.entity.Order.builder().id(1000L).checkoutCode("CHK-1").build();
        VoucherUsage usage = VoucherUsage.builder().id(1L).voucher(platform).order(anchor)
                .discountAmount(new BigDecimal("30000")).build();

        when(voucherUsageRepository.findAllByOrderId(1000L)).thenReturn(List.of(usage));
        when(orderRepository.findActiveCheckoutSiblingsWithPlatformVoucher("CHK-1", 7L, 1000L))
                .thenReturn(List.of());

        voucherService.rollbackVoucherUsage(1000L);

        assertEquals(4, platform.getUsedQuantity());
        verify(voucherUsageRepository).delete(usage);
    }

    @Test
    @DisplayName("Validate voucher sàn ném VOUCHER_NOT_PLATFORM khi mã là voucher shop")
    void validatePlatformVoucherForCheckout_ThrowsWhenStoreVoucher() {
        when(voucherRepository.findByCode("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> voucherService.validatePlatformVoucherForCheckout("UTC2DISCOUNT", 1L, new BigDecimal("500000")));
        assertEquals(VoucherErrorCode.VOUCHER_NOT_PLATFORM.getCode(), ex.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Bồi hoàn voucher không ném lỗi khi orderId là null")
    void rollbackVoucherUsage_NullOrderId_ShouldDoNothing() {
        assertDoesNotThrow(() -> voucherService.rollbackVoucherUsage(null));
        verify(voucherUsageRepository, never()).findAllByOrderId(any());
    }

    @Test
    @DisplayName("Áp dụng voucher ném lỗi khi voucher ở trạng thái không ACTIVE (VOUCHER_INACTIVE)")
    void validateVoucher_ThrowsException_WhenInactive() {
        Voucher inactiveVoucher = Voucher.builder().id(103L).code("INACTIVE_VOUCHER").status("INACTIVE").build();
        when(voucherRepository.findByCode("INACTIVE_VOUCHER")).thenReturn(Optional.of(inactiveVoucher));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                voucherService.validateVoucherForOrder("INACTIVE_VOUCHER", 1L, 10L, new BigDecimal("300000.00")));
        assertEquals(VoucherErrorCode.VOUCHER_INACTIVE.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Áp dụng voucher ném lỗi khi chưa tới thời gian bắt đầu (VOUCHER_NOT_STARTED)")
    void validateVoucher_ThrowsException_WhenNotStarted() {
        Voucher notStartedVoucher = Voucher.builder()
                .id(104L)
                .code("FUTURE_VOUCHER")
                .status("ACTIVE")
                .startTime(Instant.now().plus(2, ChronoUnit.DAYS))
                .endTime(Instant.now().plus(10, ChronoUnit.DAYS))
                .build();
        when(voucherRepository.findByCode("FUTURE_VOUCHER")).thenReturn(Optional.of(notStartedVoucher));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                voucherService.validateVoucherForOrder("FUTURE_VOUCHER", 1L, 10L, new BigDecimal("300000.00")));
        assertEquals(VoucherErrorCode.VOUCHER_NOT_STARTED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Áp dụng voucher ném lỗi khi đã hết lượt dùng toàn sàn (VOUCHER_OUT_OF_STOCK)")
    void validateVoucher_ThrowsException_WhenOutOfStock() {
        Voucher outOfStockVoucher = Voucher.builder()
                .id(105L)
                .code("OUT_OF_STOCK")
                .status("ACTIVE")
                .startTime(Instant.now().minus(1, ChronoUnit.DAYS))
                .endTime(Instant.now().plus(5, ChronoUnit.DAYS))
                .totalQuantity(10)
                .usedQuantity(10) // Hết lượt
                .build();
        when(voucherRepository.findByCode("OUT_OF_STOCK")).thenReturn(Optional.of(outOfStockVoucher));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                voucherService.validateVoucherForOrder("OUT_OF_STOCK", 1L, 10L, new BigDecimal("300000.00")));
        assertEquals(VoucherErrorCode.VOUCHER_OUT_OF_STOCK.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Áp dụng voucher ném lỗi khi đơn chưa đạt giá trị tối thiểu (VOUCHER_MIN_AMOUNT_NOT_MET)")
    void validateVoucher_ThrowsException_WhenMinAmountNotMet() {
        when(voucherRepository.findByCode("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));

        BusinessException exception = assertThrows(BusinessException.class, () ->
                voucherService.validateVoucherForOrder("UTC2DISCOUNT", 1L, 10L, new BigDecimal("100000.00"))); // Min là 200k
        assertEquals(VoucherErrorCode.VOUCHER_MIN_AMOUNT_NOT_MET.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Áp dụng voucher ném lỗi khi tài khoản đã dùng hết hạn mức cá nhân (VOUCHER_USER_LIMIT_EXCEEDED)")
    void validateVoucher_ThrowsException_WhenUserLimitExceeded() {
        when(voucherRepository.findByCode("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));
        when(voucherUsageRepository.countByVoucherIdAndUserId(100L, 1L)).thenReturn(1L); // Đã dùng 1 lần, max là 1

        BusinessException exception = assertThrows(BusinessException.class, () ->
                voucherService.validateVoucherForOrder("UTC2DISCOUNT", 1L, 10L, new BigDecimal("300000.00")));
        assertEquals(VoucherErrorCode.VOUCHER_USER_LIMIT_EXCEEDED.getCode(), exception.getErrorCode().getCode());
    }

    @Test
    @DisplayName("Seller lấy danh sách voucher của gian hàng mình thành công")
    void getMyStoreVouchers_Success() {
        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findByStoreId(10L)).thenReturn(List.of(sampleVoucher));
        when(voucherMapper.toResponse(sampleVoucher)).thenReturn(VoucherResponse.builder().id(100L).code("UTC2DISCOUNT").build());

        List<VoucherResponse> responses = voucherService.getMyStoreVouchers(1L);

        assertNotNull(responses);
        assertEquals(1, responses.size());
        // Seller vẫn thấy cả mã hết hạn / tạm dừng: không dùng bộ lọc "còn dùng được" của buyer.
        verify(voucherRepository, never()).findUsableByStoreId(anyLong(), any());
    }

    @Test
    @DisplayName("Lưu voucher vào ví thành công")
    void saveVoucherToWallet_Success() {
        when(voucherRepository.findByCodeIgnoreCase("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));
        when(userVoucherRepository.existsByUserIdAndVoucherId(1L, sampleVoucher.getId())).thenReturn(false);
        when(voucherUsageRepository.countByVoucherIdAndUserId(sampleVoucher.getId(), 1L)).thenReturn(0L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser));

        com.b2c.flash_sale_b2c_UTC2.voucher.dto.SaveVoucherRequest request =
                com.b2c.flash_sale_b2c_UTC2.voucher.dto.SaveVoucherRequest.builder().code("UTC2DISCOUNT").build();

        com.b2c.flash_sale_b2c_UTC2.voucher.dto.UserVoucherResponse response = voucherService.saveVoucherToWallet(1L, request);

        assertNotNull(response);
        assertEquals("UTC2DISCOUNT", response.getCode());
        assertEquals("ACTIVE", response.getStatus());
        verify(userVoucherRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("Lưu voucher thất bại khi voucher đã được lưu trước đó")
    void saveVoucherToWallet_AlreadySaved_ThrowsConflict() {
        when(voucherRepository.findByCodeIgnoreCase("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));
        when(userVoucherRepository.existsByUserIdAndVoucherId(1L, sampleVoucher.getId())).thenReturn(true);

        com.b2c.flash_sale_b2c_UTC2.voucher.dto.SaveVoucherRequest request =
                com.b2c.flash_sale_b2c_UTC2.voucher.dto.SaveVoucherRequest.builder().code("UTC2DISCOUNT").build();

        BusinessException ex = assertThrows(BusinessException.class, () -> voucherService.saveVoucherToWallet(1L, request));
        assertEquals(VoucherErrorCode.VOUCHER_ALREADY_SAVED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Lưu voucher thất bại khi đã hết lượt dùng của user")
    void saveVoucherToWallet_UserLimitExceeded_ThrowsBadRequest() {
        when(voucherRepository.findByCodeIgnoreCase("UTC2DISCOUNT")).thenReturn(Optional.of(sampleVoucher));
        when(userVoucherRepository.existsByUserIdAndVoucherId(1L, sampleVoucher.getId())).thenReturn(false);
        when(voucherUsageRepository.countByVoucherIdAndUserId(sampleVoucher.getId(), 1L)).thenReturn(1L);

        com.b2c.flash_sale_b2c_UTC2.voucher.dto.SaveVoucherRequest request =
                com.b2c.flash_sale_b2c_UTC2.voucher.dto.SaveVoucherRequest.builder().code("UTC2DISCOUNT").build();

        BusinessException ex = assertThrows(BusinessException.class, () -> voucherService.saveVoucherToWallet(1L, request));
        assertEquals(VoucherErrorCode.VOUCHER_USER_LIMIT_EXCEEDED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Lấy danh sách voucher trong ví thành công")
    void getMyVouchers_Success() {
        com.b2c.flash_sale_b2c_UTC2.voucher.entity.UserVoucher uv =
                com.b2c.flash_sale_b2c_UTC2.voucher.entity.UserVoucher.builder()
                        .id(1L)
                        .user(sampleUser)
                        .voucher(sampleVoucher)
                        .savedAt(Instant.now())
                        .build();

        when(userVoucherRepository.findAllByUserIdWithVoucherAndStore(1L)).thenReturn(List.of(uv));
        when(voucherUsageRepository.countByUserIdAndVoucherIdIn(eq(1L), anyList())).thenReturn(List.<Object[]>of(new Object[]{sampleVoucher.getId(), 0L}));

        List<com.b2c.flash_sale_b2c_UTC2.voucher.dto.UserVoucherResponse> responses = voucherService.getMyVouchers(1L);

        assertNotNull(responses);
        assertEquals(1, responses.size());
        assertEquals("UTC2DISCOUNT", responses.get(0).getCode());
        assertEquals("ACTIVE", responses.get(0).getStatus());
    }

    @Test
    @DisplayName("Seller xem chi tiết voucher của gian hàng mình thành công")
    void getSellerVoucherDetail_Success() {
        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(100L)).thenReturn(Optional.of(sampleVoucher));
        when(voucherMapper.toResponse(sampleVoucher)).thenReturn(VoucherResponse.builder().id(100L).code("UTC2DISCOUNT").build());

        VoucherResponse response = voucherService.getSellerVoucherDetail(1L, 100L);

        assertNotNull(response);
        assertEquals(100L, response.getId());
        assertEquals("UTC2DISCOUNT", response.getCode());
    }

    @Test
    @DisplayName("Seller xem chi tiết voucher ném lỗi khi không tìm thấy voucher")
    void getSellerVoucherDetail_NotFound_ThrowsException() {
        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(999L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> voucherService.getSellerVoucherDetail(1L, 999L));
        assertEquals(VoucherErrorCode.VOUCHER_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("Seller xem chi tiết voucher của shop khác ném lỗi VOUCHER_STORE_MISMATCH")
    void getSellerVoucherDetail_StoreMismatch_ThrowsException() {
        Store otherStore = Store.builder().id(99L).build();
        Voucher otherVoucher = Voucher.builder().id(200L).store(otherStore).build();

        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(200L)).thenReturn(Optional.of(otherVoucher));

        BusinessException ex = assertThrows(BusinessException.class, () -> voucherService.getSellerVoucherDetail(1L, 200L));
        assertEquals(com.b2c.flash_sale_b2c_UTC2.store.exception.StoreErrorCode.STORE_ACCESS_DENIED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Seller cập nhật voucher thành công")
    void updateSellerVoucher_Success() {
        UpdateVoucherRequest updateRequest = UpdateVoucherRequest.builder()
                .discountType("FIXED_AMOUNT")
                .discountValue(new BigDecimal("60000.00"))
                .minOrderAmount(new BigDecimal("250000.00"))
                .totalQuantity(20)
                .userUsageLimit(2)
                .startTime(Instant.now())
                .endTime(Instant.now().plus(10, ChronoUnit.DAYS))
                .status("ACTIVE")
                .build();

        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(100L)).thenReturn(Optional.of(sampleVoucher));
        when(voucherRepository.save(any(Voucher.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(voucherMapper.toResponse(any(Voucher.class))).thenReturn(VoucherResponse.builder().id(100L).code("UTC2DISCOUNT").totalQuantity(20).build());

        VoucherResponse response = voucherService.updateSellerVoucher(1L, 100L, updateRequest);

        assertNotNull(response);
        assertEquals(20, response.getTotalQuantity());
        verify(voucherRepository).save(sampleVoucher);
    }

    @Test
    @DisplayName("Seller cập nhật voucher với tổng số lượng nhỏ hơn số lượng đã dùng ném INVALID_TOTAL_QUANTITY")
    void updateSellerVoucher_InvalidTotalQuantity_ThrowsException() {
        Voucher usedVoucher = Voucher.builder()
                .id(100L)
                .store(sampleStore)
                .usedQuantity(5)
                .build();

        UpdateVoucherRequest updateRequest = UpdateVoucherRequest.builder()
                .discountType("FIXED_AMOUNT")
                .discountValue(new BigDecimal("60000.00"))
                .minOrderAmount(new BigDecimal("250000.00"))
                .totalQuantity(4) // nhỏ hơn 5
                .userUsageLimit(1)
                .startTime(Instant.now())
                .endTime(Instant.now().plus(10, ChronoUnit.DAYS))
                .build();

        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(100L)).thenReturn(Optional.of(usedVoucher));

        BusinessException ex = assertThrows(BusinessException.class, () -> voucherService.updateSellerVoucher(1L, 100L, updateRequest));
        assertEquals(VoucherErrorCode.INVALID_TOTAL_QUANTITY, ex.getErrorCode());
    }

    @Test
    @DisplayName("Seller xóa voucher chưa có lượt sử dụng thành công")
    void deleteSellerVoucher_Success() {
        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(100L)).thenReturn(Optional.of(sampleVoucher));
        when(voucherUsageRepository.existsByVoucherId(100L)).thenReturn(false);

        voucherService.deleteSellerVoucher(1L, 100L);

        verify(userVoucherRepository, times(1)).deleteByVoucherId(100L);
        verify(voucherRepository, times(1)).delete(sampleVoucher);
    }

    @Test
    @DisplayName("Seller xóa voucher thất bại khi đã có lượt sử dụng trong Voucher entity")
    void deleteSellerVoucher_UsedQuantityGreaterThanZero_ThrowsException() {
        Voucher usedVoucher = Voucher.builder()
                .id(100L)
                .store(sampleStore)
                .usedQuantity(1)
                .build();

        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(100L)).thenReturn(Optional.of(usedVoucher));

        BusinessException ex = assertThrows(BusinessException.class, () -> voucherService.deleteSellerVoucher(1L, 100L));
        assertEquals(VoucherErrorCode.VOUCHER_CANNOT_DELETE, ex.getErrorCode());
        verify(voucherRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Seller xóa voucher thất bại khi đã có bản ghi trong VoucherUsage")
    void deleteSellerVoucher_VoucherUsageExists_ThrowsException() {
        when(storeRepository.findByUserId(1L)).thenReturn(Optional.of(sampleStore));
        when(voucherRepository.findById(100L)).thenReturn(Optional.of(sampleVoucher));
        when(voucherUsageRepository.existsByVoucherId(100L)).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class, () -> voucherService.deleteSellerVoucher(1L, 100L));
        assertEquals(VoucherErrorCode.VOUCHER_CANNOT_DELETE, ex.getErrorCode());
        verify(voucherRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Voucher sàn công khai: chỉ lấy mã còn dùng được tại thời điểm hiện tại (không trả mã hết hạn)")
    void getPlatformVouchers_onlyUsableNow() {
        Voucher platform = Voucher.builder().id(7L).code("VMS1212").status("ACTIVE").build();
        VoucherResponse mapped = new VoucherResponse();
        when(voucherRepository.findUsablePlatformVouchers(any(Instant.class))).thenReturn(List.of(platform));
        when(voucherMapper.toResponse(platform)).thenReturn(mapped);
        Instant before = Instant.now();

        List<VoucherResponse> result = voucherService.getPlatformVouchers();

        assertEquals(List.of(mapped), result);
        org.mockito.ArgumentCaptor<Instant> now = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(voucherRepository).findUsablePlatformVouchers(now.capture());
        assertFalse(now.getValue().isBefore(before));
        verify(voucherRepository, never()).findByStoreIdIsNull();
    }

    @Test
    @DisplayName("Voucher của shop công khai: chỉ lấy mã còn dùng được tại thời điểm hiện tại")
    void getStoreVouchers_onlyUsableNow() {
        VoucherResponse mapped = new VoucherResponse();
        when(voucherRepository.findUsableByStoreId(eq(10L), any(Instant.class))).thenReturn(List.of(sampleVoucher));
        when(voucherMapper.toResponse(sampleVoucher)).thenReturn(mapped);

        List<VoucherResponse> result = voucherService.getStoreVouchers(10L);

        assertEquals(List.of(mapped), result);
        verify(voucherRepository, never()).findByStoreId(10L);
    }
}
