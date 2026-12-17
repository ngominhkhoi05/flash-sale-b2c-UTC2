package com.b2c.flash_sale_b2c_UTC2.product.service;

import com.b2c.flash_sale_b2c_UTC2.flashsale.entity.FlashSaleItem;
import com.b2c.flash_sale_b2c_UTC2.flashsale.entity.FlashSaleSlot;
import com.b2c.flash_sale_b2c_UTC2.flashsale.repository.FlashSaleItemRepository;
import com.b2c.flash_sale_b2c_UTC2.image.enums.ImageOwnerType;
import com.b2c.flash_sale_b2c_UTC2.image.service.ImageService;
import com.b2c.flash_sale_b2c_UTC2.product.dto.ProductDetailResponse;
import com.b2c.flash_sale_b2c_UTC2.product.dto.ProductVariantResponse;
import com.b2c.flash_sale_b2c_UTC2.product.entity.Category;
import com.b2c.flash_sale_b2c_UTC2.product.entity.Product;
import com.b2c.flash_sale_b2c_UTC2.product.entity.ProductVariant;
import com.b2c.flash_sale_b2c_UTC2.product.mapper.ProductVariantMapper;
import com.b2c.flash_sale_b2c_UTC2.product.mapper.ProductVariantMapperImpl;
import com.b2c.flash_sale_b2c_UTC2.product.repository.ProductRepository;
import com.b2c.flash_sale_b2c_UTC2.product.repository.ProductVariantRepository;
import com.b2c.flash_sale_b2c_UTC2.review.repository.ProductReviewRepository;
import com.b2c.flash_sale_b2c_UTC2.store.entity.Store;
import com.b2c.flash_sale_b2c_UTC2.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for ProductServiceImpl.buildProductDetailResponse():
 * - Rating fields (ratingAvg, ratingCount, soldCount)
 * - Price range fields (minPrice, maxPrice)
 * - Discount percent from FlashSale
 * - Images list
 * - Empty-over-null contract: all nullable JSONB fields default to [] / {} / 0 instead of null
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProductServiceDetailResponseTest {


    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductVariantRepository productVariantRepository;

    @Mock
    private ProductReviewRepository productReviewRepository;

    @Mock
    private FlashSaleItemRepository flashSaleItemRepository;

    @Mock
    private ImageService imageService;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    // Real mapper (no runtime deps)
    private final ProductVariantMapper productVariantMapper = new ProductVariantMapperImpl();

    // Manually instantiated service with all dependencies
    private ProductServiceImpl productService;

    private Store approvedStore;
    private Category category;

    @BeforeEach
    void setUp() {
        User seller = User.builder().id(10L).email("seller@test.com").build();
        approvedStore = Store.builder()
                .id(100L)
                .user(seller)
                .storeName("Test Shop")
                .status("APPROVED")
                .build();
        category = Category.builder().id(1).name("Test Category").slug("test").build();

        // Stub Redis: opsForValue() returns mock, get() returns null (Redis miss)
        var valueOps = org.mockito.Mockito.mock(org.springframework.data.redis.core.ValueOperations.class);
        org.mockito.Mockito.when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        org.mockito.Mockito.when(valueOps.get(org.mockito.ArgumentMatchers.any())).thenReturn(null);

        productService = new ProductServiceImpl(
                productRepository,
                productVariantRepository,
                null, // categoryRepository not needed for getPublicProductDetail
                null, // storeRepository not needed
                null, // orderItemRepository not needed
                flashSaleItemRepository,
                productReviewRepository,
                productVariantMapper,
                imageService,
                null, // imageRepository not needed
                stringRedisTemplate,
                eventPublisher
        );
    }

    private Product makeProduct(Long id, Integer totalSold) {
        return Product.builder()
                .id(id)
                .store(approvedStore)
                .category(category)
                .name("Test Product " + id)
                .description("Description")
                .status("ACTIVE")
                .totalSold(totalSold)
                .createdAt(Instant.now())
                .build();
    }

    private ProductVariant makeVariant(Long id, Long productId, BigDecimal price) {
        Product p = makeProduct(productId, 150);
        return ProductVariant.builder()
                .id(id)
                .product(p)
                .sku("SKU-" + id)
                .variantName("Variant " + id)
                .originalPrice(price)
                .stockQuantity(100)
                .status("ACTIVE")
                .build();
    }

    private void defaultMocks(Long productId) {
        when(productReviewRepository.avgRatingByProductId(productId)).thenReturn(null);
        when(productReviewRepository.countByProductIdAndVisible(productId)).thenReturn(0L);
        when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of());
        when(imageService.getPrimaryImage(any(), eq(productId))).thenReturn(null);
        when(imageService.listImages(any(), eq(productId))).thenReturn(List.of());
    }

    // NOTE: Since buildProductDetailResponse is private, we test through getPublicProductDetail.
    // To avoid NPE in buildProductDetailResponse from variant-image map (variant.id=null in test),
    // we mock productVariantRepository.findByProductIdAndStatus to return empty list
    // and instead pass an empty list to buildProductDetailResponse via getPublicProductDetail flow.

    @Nested
    @DisplayName("ratingAvg and ratingCount")
    class RatingFields {

        @Test
        @DisplayName("Happy: product has reviews -> ratingAvg=4.5, ratingCount=10")
        void withReviews_PopulatesRatingFields() {
            Long productId = 200L;
            Product product = makeProduct(productId, 150);
            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(List.of());
            when(productReviewRepository.avgRatingByProductId(productId)).thenReturn(4.5);
            when(productReviewRepository.countByProductIdAndVisible(productId)).thenReturn(10L);
            when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of());
            when(imageService.getPrimaryImage(any(), eq(productId))).thenReturn(null);
            when(imageService.listImages(any(), eq(productId))).thenReturn(List.of());

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertEquals(4.5, result.getRatingAvg());
            assertEquals(10, result.getRatingCount());
            assertEquals(150, result.getSoldCount());
        }

        @Test
        @DisplayName("Edge: no reviews -> ratingAvg=0.0, ratingCount=0")
        void noReviews_DefaultsToZero() {
            Long productId = 200L;
            Product product = makeProduct(productId, 50);
            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(List.of());
            defaultMocks(productId);
            // avgRating returns null -> service should default to 0.0
            when(productReviewRepository.avgRatingByProductId(productId)).thenReturn(null);
            when(productReviewRepository.countByProductIdAndVisible(productId)).thenReturn(0L);

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertEquals(0.0, result.getRatingAvg());
            assertEquals(0, result.getRatingCount());
            assertEquals(50, result.getSoldCount());
        }
    }

    @Nested
    @DisplayName("minPrice and maxPrice")
    class PriceRangeFields {

        @Test
        @DisplayName("Happy: 3 ACTIVE variants priced 100k/200k/300k -> minPrice=100k, maxPrice=300k")
        void threeActiveVariants_PriceRangeCorrect() {
            Long productId = 200L;
            Product product = makeProduct(productId, 0);
            List<ProductVariant> variants = List.of(
                    makeVariant(1L, productId, new BigDecimal("100000")),
                    makeVariant(2L, productId, new BigDecimal("200000")),
                    makeVariant(3L, productId, new BigDecimal("300000"))
            );
            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(variants);
            when(productReviewRepository.avgRatingByProductId(productId)).thenReturn(null);
            when(productReviewRepository.countByProductIdAndVisible(productId)).thenReturn(0L);
            when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of());
            when(imageService.getPrimaryImage(any(), eq(productId))).thenReturn(null);
            when(imageService.listImages(any(), eq(productId))).thenReturn(List.of());

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertEquals(new BigDecimal("100000"), result.getMinPrice());
            assertEquals(new BigDecimal("300000"), result.getMaxPrice());
        }

        @Test
        @DisplayName("Edge: 1 ACTIVE variant priced 500k -> minPrice=maxPrice=500k")
        void singleActiveVariant_PriceEqualsMinAndMax() {
            Long productId = 201L;
            Product product = makeProduct(productId, 0);
            List<ProductVariant> variants = List.of(
                    makeVariant(10L, productId, new BigDecimal("500000"))
            );
            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(variants);
            when(productReviewRepository.avgRatingByProductId(productId)).thenReturn(null);
            when(productReviewRepository.countByProductIdAndVisible(productId)).thenReturn(0L);
            when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of());
            when(imageService.getPrimaryImage(any(), eq(productId))).thenReturn(null);
            when(imageService.listImages(any(), eq(productId))).thenReturn(List.of());

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertEquals(new BigDecimal("500000"), result.getMinPrice());
            assertEquals(new BigDecimal("500000"), result.getMaxPrice());
        }

        @Test
        @DisplayName("Edge: 0 ACTIVE variants -> minPrice=maxPrice=ZERO (Empty-over-Null contract)")
        void noActiveVariants_BothZero() {
            Long productId = 202L;
            Product product = makeProduct(productId, 0);
            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(List.of());
            when(productReviewRepository.avgRatingByProductId(productId)).thenReturn(null);
            when(productReviewRepository.countByProductIdAndVisible(productId)).thenReturn(0L);
            when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of());
            when(imageService.getPrimaryImage(any(), eq(productId))).thenReturn(null);
            when(imageService.listImages(any(), eq(productId))).thenReturn(List.of());

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertEquals(BigDecimal.ZERO, result.getMinPrice());
            assertEquals(BigDecimal.ZERO, result.getMaxPrice());
        }

        @Test
        @DisplayName("Edge: mixed ACTIVE+INACTIVE -> only ACTIVE variant counted (100k, not 999k)")
        void mixedActiveInactive_OnlyActiveConsidered() {
            Long productId = 203L;
            Product product = makeProduct(productId, 0);
            // Build ACTIVE list passed by repository — INACTIVE variants are NOT in the list
            // (controller flow filters via findByProductIdAndStatus(productId, "ACTIVE")).
            // Defensive test: even if an INACTIVE slips in, it must be ignored by service.
            ProductVariant active = makeVariant(20L, productId, new BigDecimal("100000"));
            active.setStatus("ACTIVE");
            ProductVariant inactive = makeVariant(21L, productId, new BigDecimal("999000"));
            inactive.setStatus("INACTIVE");
            List<ProductVariant> variants = List.of(active, inactive);

            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(variants);
            when(productReviewRepository.avgRatingByProductId(productId)).thenReturn(null);
            when(productReviewRepository.countByProductIdAndVisible(productId)).thenReturn(0L);
            when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of());
            when(imageService.getPrimaryImage(any(), eq(productId))).thenReturn(null);
            when(imageService.listImages(any(), eq(productId))).thenReturn(List.of());

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertEquals(new BigDecimal("100000"), result.getMinPrice());
            assertEquals(new BigDecimal("100000"), result.getMaxPrice());
        }
    }

    @Nested
    @DisplayName("discountPercent")
    class DiscountPercentField {

        @Test
        @DisplayName("Happy: 1 ACTIVE FlashSaleItem at 80k, original 200k -> discountPercent=60")
        void withActiveFlashSale_DiscountCorrect() {
            Long productId = 200L;
            Product product = makeProduct(productId, 0);
            ProductVariant v = makeVariant(5L, productId, new BigDecimal("200000"));
            FlashSaleSlot activeSlot = FlashSaleSlot.builder().id(1L).status("ACTIVE").build();
            FlashSaleItem fsItem = FlashSaleItem.builder()
                    .id(10L)
                    .variant(v)
                    .flashSalePrice(new BigDecimal("80000"))
                    .status("APPROVED")
                    .slot(activeSlot)
                    .build();

            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(List.of());
            defaultMocks(productId);
            when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of(fsItem));

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            // (200000 - 80000) / 200000 * 100 = 60
            assertEquals(60, result.getDiscountPercent());
        }

        @Test
        @DisplayName("Edge: no ACTIVE FlashSaleItem -> discountPercent=null")
        void noActiveFlashSale_DiscountNull() {
            Long productId = 200L;
            Product product = makeProduct(productId, 0);
            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(List.of());
            defaultMocks(productId);
            when(flashSaleItemRepository.findActiveByProductId(productId)).thenReturn(List.of());

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertNull(result.getDiscountPercent());
        }
    }

    @Nested
    @DisplayName("images")
    class ImagesField {

        @Test
        @DisplayName("Edge: no images -> images=[]")
        void noImages_EmptyList() {
            Long productId = 200L;
            Product product = makeProduct(productId, 0);
            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(List.of());
            defaultMocks(productId);
            when(imageService.listImages(ImageOwnerType.PRODUCT, productId)).thenReturn(List.of());

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertNotNull(result.getImages());
            assertEquals(0, result.getImages().size());
        }
    }

    @Nested
    @DisplayName("Empty Over Null Contract")
    class EmptyOverNullContract {

        @Test
        @DisplayName("Product with null JSONB fields -> returns empty lists, empty map, and 0s, NEVER null")
        void nullFields_ReturnEmptyOverNull() {
            Long productId = 300L;
            Product product = makeProduct(productId, 0);
            product.setSlug(null);
            product.setDescriptionRich(null);
            product.setSpecs(null);
            product.setFeatures(null);
            product.setCommitments(null);
            product.setSizeChart(null);
            product.setTierVariationConfigs(null);

            when(productRepository.findByIdWithStoreAndCategory(productId))
                    .thenReturn(java.util.Optional.of(product));
            when(productVariantRepository.findByProductIdAndStatus(productId, "ACTIVE"))
                    .thenReturn(List.of());
            defaultMocks(productId);

            ProductDetailResponse result = productService.getPublicProductDetail(productId);

            assertNotNull(result);
            assertEquals("", result.getSlug());
            assertNotNull(result.getDescriptionRich());
            assertNotNull(result.getSpecs());
            assertNotNull(result.getFeatures());
            assertNotNull(result.getCommitments());
            assertNotNull(result.getSizeChart());
            assertNotNull(result.getVouchers());
            assertNotNull(result.getRelatedSameStore());
            assertNotNull(result.getRelatedBestSellers());
            assertNotNull(result.getTierVariationConfigs());
            assertNotNull(result.getRatingDistribution());
            assertEquals(0, result.getQuestionCount());
            assertEquals(0.0, result.getRatingAvg());
            assertEquals(0, result.getRatingCount());
            assertEquals(0, result.getSoldCount());
        }
    }
}

