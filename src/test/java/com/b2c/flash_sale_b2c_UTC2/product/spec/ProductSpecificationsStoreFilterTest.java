package com.b2c.flash_sale_b2c_UTC2.product.spec;

import com.b2c.flash_sale_b2c_UTC2.product.dto.ProductFilterRequest;
import com.b2c.flash_sale_b2c_UTC2.product.entity.Product;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

/**
 * Store page (`/stores/{id}`) lists products via GET /api/v1/products?storeId=…;
 * the storeId filter must reach the JPA predicate.
 */
class ProductSpecificationsStoreFilterTest {

    @SuppressWarnings("unchecked")
    private final Root<Product> root = mock(Root.class, RETURNS_DEEP_STUBS);
    private final CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
    private final CriteriaBuilder cb = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);

    @Test
    @DisplayName("storeEquals(null) adds no restriction")
    void storeEquals_null_isConjunction() {
        Predicate all = mock(Predicate.class);
        when(cb.conjunction()).thenReturn(all);

        Predicate p = ProductSpecifications.storeEquals(null).toPredicate(root, query, cb);

        assertSame(all, p);
        verify(cb, never()).equal(any(), eq(13L));
    }

    @Test
    @DisplayName("storeEquals(13) compares product.store.id with 13")
    void storeEquals_value_comparesStoreId() {
        Path<Object> storeId = mock(Path.class);
        when(root.get("store").get("id")).thenReturn(storeId);
        Predicate eq13 = mock(Predicate.class);
        when(cb.equal(storeId, 13L)).thenReturn(eq13);

        Predicate p = ProductSpecifications.storeEquals(13L).toPredicate(root, query, cb);

        assertSame(eq13, p);
    }

    @Test
    @DisplayName("fromFilterRequest applies the storeId filter")
    void fromFilterRequest_appliesStoreId() {
        Path<Object> storeId = mock(Path.class);
        when(root.get("store").get("id")).thenReturn(storeId);
        ProductFilterRequest filter = ProductFilterRequest.builder().storeId(13L).build();

        ProductSpecifications.fromFilterRequest(filter).toPredicate(root, query, cb);

        verify(cb).equal(storeId, 13L);
    }

    @Test
    @DisplayName("hasDiscount / hasActiveFlashSale do not force DISTINCT (Postgres rejects DISTINCT + ORDER BY price subquery)")
    void subqueryFilters_doNotForceDistinct() {
        ProductSpecifications.hasDiscount().toPredicate(root, query, cb);
        ProductSpecifications.hasActiveFlashSale().toPredicate(root, query, cb);

        verify(query, never()).distinct(true);
    }
}
