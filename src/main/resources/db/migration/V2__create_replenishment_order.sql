CREATE TABLE replenishment_order (
    id CHAR(36) NOT NULL PRIMARY KEY,
    sku_id BIGINT NOT NULL,
    horizon_days INT NOT NULL CHECK (horizon_days BETWEEN 1 AND 30),
    status VARCHAR(16) NOT NULL CHECK (status IN ('DRAFT', 'CONFIRMED')),
    snapshot JSON NOT NULL,
    snapshot_hash CHAR(64) NOT NULL,
    confirmed_quantity BIGINT CHECK (confirmed_quantity > 0),
    confirmed_by VARCHAR(80),
    created_at DATETIME(6) NOT NULL,
    confirmed_at DATETIME(6),
    FOREIGN KEY (sku_id) REFERENCES sku(id)
);
