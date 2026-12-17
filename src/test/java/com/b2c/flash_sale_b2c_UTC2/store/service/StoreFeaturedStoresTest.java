package com.b2c.flash_sale_b2c_UTC2.store.service;

import com.b2c.flash_sale_b2c_UTC2.image.dto.ImageResponse;
import com.b2c.flash_sale_b2c_UTC2.image.enums.ImageOwnerType;
import com.b2c.flash_sale_b2c_UTC2.image.repository.ImageRepository;
import com.b2c.flash_sale_b2c_UTC2.image.service.ImageService;
import com.b2c.flash_sale_b2c_UTC2.product.entity.Product;
import com.b2c.flash_sale_b2c_UTC2.product.repository.ProductRepository;
import com.b2c.flash_sale_b2c_UTC2.review.repository.ProductReviewRepository;
import com.b2c.flash_sale_b2c_UTC2.store.dto.FeaturedStoreResponse;
import com.b2c.flash_sale_b2c_UTC2.store.entity.Store;
import com.b2c.flash_sale_b2c_UTC2.store.enums.StoreTier;
import com.b2c.flash_sale_b2c_UTC2.store.repository.StoreFollowerRepository;
import com.b2c.flash_sale_b2c_UTC2.store.repository.StoreRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Homepage "SHOP NỔI BẬT CHÍNH HÃNG" (GET /api/v1/stores/featured) must show real
 * OFFICIAL_MALL shops with real rating / followers / product count / thumbnails —
 * previously every field was a hardcoded placeholder (rating 0, 0 products, verified=true).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoreFeaturedStoresTest {

    @Mock private StoreRepository storeRepository;
    @Mock private StoreFollowerRepository storeFollowerRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductReviewRepository productReviewRepository;
    @Mock private ImageRepository imageRepository;
    @Mock private ImageService imageService;

    @InjectMocks private StoreServiceImpl storeService;

    private static ImageResponse img(String url) {
        ImageResponse r = new ImageResponse();
        r.setUrl(url);
        return r;
    }

    @Test
    @DisplayName("only OFFICIAL_MALL approved shops are requested")
    void requestsOnlyMallShops() {
        when(storeRepository.findFeaturedStores(eq(StoreTier.OFFICIAL_MALL), any(Pageable.class))).thenReturn(List.of());

        assertTrue(storeService.getFeaturedStores(4).isEmpty());

        verify(storeRepository).findFeaturedStores(eq(StoreTier.OFFICIAL_MALL), any(Pageable.class));
    }

    @Test
    @DisplayName("maps real rating, review count, followers, active product count and top-selling thumbnails")
    void mapsRealAggregates() {
        Store mall = Store.builder().id(1L).storeName("TechZone Official").tier(StoreTier.OFFICIAL_MALL)
                .status("APPROVED").createdAt(Instant.parse("2026-01-01T00:00:00Z")).build();
        when(storeRepository.findFeaturedStores(eq(StoreTier.OFFICIAL_MALL), any(Pageable.class))).thenReturn(List.of(mall));
        when(imageRepository.findFirstByOwnerTypeAndOwnerIdAndStatus(ImageOwnerType.STORE, 1L, "ACTIVE")).thenReturn(Optional.empty());
        when(productReviewRepository.avgRatingsByStoreIds(List.of(1L))).thenReturn(List.<Object[]>of(new Object[]{1L, 4.26}));
        when(productReviewRepository.countRatingsByStoreIds(List.of(1L))).thenReturn(List.<Object[]>of(new Object[]{1L, 161L}));
        when(storeFollowerRepository.countByStoreIds(List.of(1L))).thenReturn(List.<Object[]>of(new Object[]{1L, 87L}));
        when(productRepository.countActiveProductsByStoreIds(List.of(1L))).thenReturn(List.<Object[]>of(new Object[]{1L, 34L}));
        Product top1 = Product.builder().id(11L).build();
        Product top2 = Product.builder().id(12L).build();
        when(productRepository.findTop3ByStoreIdAndStatusOrderByTotalSoldDescIdAsc(1L, "ACTIVE")).thenReturn(List.of(top1, top2));
        when(imageService.getPrimaryImagesByOwnerIds(ImageOwnerType.PRODUCT, List.of(11L, 12L)))
                .thenReturn(Map.of(11L, img("https://img/11.jpg"), 12L, img("https://img/12.jpg")));

        List<FeaturedStoreResponse> result = storeService.getFeaturedStores(4);

        assertEquals(1, result.size());
        FeaturedStoreResponse r = result.get(0);
        assertEquals("TechZone Official", r.getName());
        assertTrue(r.getVerified());
        assertEquals(4.3, r.getRating());
        assertEquals(161L, r.getTotalRatings());
        assertEquals(87L, r.getFollowers());
        assertEquals(34, r.getTotalProducts());
        assertEquals(List.of("https://img/11.jpg", "https://img/12.jpg"), r.getProductThumbnails());
    }

    @Test
    @DisplayName("shop without reviews / followers / products gets zeros, not nulls")
    void missingAggregatesAreZero() {
        Store mall = Store.builder().id(2L).storeName("New Mall").tier(StoreTier.OFFICIAL_MALL).status("APPROVED").build();
        when(storeRepository.findFeaturedStores(eq(StoreTier.OFFICIAL_MALL), any(Pageable.class))).thenReturn(List.of(mall));
        when(imageRepository.findFirstByOwnerTypeAndOwnerIdAndStatus(any(), anyLong(), anyString())).thenReturn(Optional.empty());

        FeaturedStoreResponse r = storeService.getFeaturedStores(4).get(0);

        assertEquals(0.0, r.getRating());
        assertEquals(0L, r.getTotalRatings());
        assertEquals(0L, r.getFollowers());
        assertEquals(0, r.getTotalProducts());
        assertEquals(List.of(), r.getProductThumbnails());
    }
}
