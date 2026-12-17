package com.b2c.flash_sale_b2c_UTC2.store.mapper;

import com.b2c.flash_sale_b2c_UTC2.store.dto.StoreResponse;
import com.b2c.flash_sale_b2c_UTC2.store.entity.Store;
import com.b2c.flash_sale_b2c_UTC2.store.enums.StoreTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The public store page (/stores/{id}) shows the MALL badge only for OFFICIAL_MALL shops,
 * so GET /api/v1/stores/{id} must expose the shop tier.
 */
class StoreMapperTierTest {

    private final StoreMapper mapper = new StoreMapperImpl();

    @Test
    @DisplayName("toResponse exposes the store tier (OFFICIAL_MALL)")
    void toResponse_exposesTier() {
        Store store = Store.builder().id(1L).storeName("TechZone Official").tier(StoreTier.OFFICIAL_MALL).build();

        StoreResponse response = mapper.toResponse(store);

        assertEquals(StoreTier.OFFICIAL_MALL, response.getTier());
    }

    @Test
    @DisplayName("toResponse keeps NORMAL tier for regular shops")
    void toResponse_normalTier() {
        Store store = Store.builder().id(13L).storeName("Menswear Saigon").build();

        assertEquals(StoreTier.NORMAL, mapper.toResponse(store).getTier());
    }
}
