-- ===================================================================
-- Flash Sale B2C - UTC2 Database Migration V18
-- Bổ sung contract checkout giỏ hàng (FE handoff 2026-12-16):
--   - Voucher sàn áp cho cả lần checkout (phân bổ theo tỉ lệ vào từng đơn shop)
--   - Phí vận chuyển, phí VibeCare, ghi chú của người mua trên từng đơn
--   - Mã nhóm checkout để liên kết các đơn tách từ cùng một lần thanh toán
-- ===================================================================

ALTER TABLE orders ADD COLUMN IF NOT EXISTS checkout_code VARCHAR(50);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS platform_voucher_id BIGINT REFERENCES vouchers(id);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS platform_voucher_discount_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00
    CHECK (platform_voucher_discount_amount >= 0);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS shipping_fee DECIMAL(15,2) NOT NULL DEFAULT 0.00
    CHECK (shipping_fee >= 0);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS vibe_care_fee_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00
    CHECK (vibe_care_fee_amount >= 0);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS buyer_note VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_orders_checkout_code
    ON orders(checkout_code);

CREATE INDEX IF NOT EXISTS idx_orders_platform_voucher_id
    ON orders(platform_voucher_id);

-- Một đơn có thể đồng thời mang 1 voucher shop và 1 voucher sàn
-- => bỏ UNIQUE(order_id), thay bằng UNIQUE(order_id, voucher_id).
ALTER TABLE voucher_usages DROP CONSTRAINT IF EXISTS voucher_usages_order_id_key;
ALTER TABLE voucher_usages ADD CONSTRAINT uk_voucher_usages_order_voucher UNIQUE (order_id, voucher_id);
